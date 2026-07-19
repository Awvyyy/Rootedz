BEGIN;

/*
 * Serialize concurrent executions of this migration. The table locks below
 * also block application writes for the short reconciliation window, ensuring
 * that removing invalid likes and rebuilding every denormalized counter happen
 * against one consistent database state.
 */
SELECT pg_advisory_xact_lock(hashtext('rooted:002_social_counters_and_branch_likes'));

CREATE TABLE IF NOT EXISTS branch_likes (
    id UUID PRIMARY KEY,
    branch_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

LOCK TABLE users, branches, leaves, leaf_likes, branch_likes
    IN SHARE ROW EXCLUSIVE MODE;

/* Support reconciliation and the feed/account ownership queries after rollout. */
CREATE INDEX IF NOT EXISTS idx_roots_author_id
    ON roots (author_id);

CREATE INDEX IF NOT EXISTS idx_roots_activity_title_id
    ON roots (activity_rating DESC, title ASC, id ASC);

CREATE INDEX IF NOT EXISTS idx_branches_author_id
    ON branches (author_id);

CREATE INDEX IF NOT EXISTS idx_branches_created_id
    ON branches (created_at DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_branches_root_created_id
    ON branches (root_id, created_at DESC, id DESC);

DROP INDEX IF EXISTS idx_branches_created_at;
DROP INDEX IF EXISTS idx_branches_root_created_at;

CREATE INDEX IF NOT EXISTS idx_leaves_author_id
    ON leaves (author_id);

CREATE INDEX IF NOT EXISTS idx_leaves_branch_created_id
    ON leaves (branch_id, created_at ASC, id ASC);

/*
 * Add constraints defensively in case a previous interrupted/manual rollout
 * created the table without completing its constraints.
 */
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'branch_likes'::regclass
          AND conname = 'uq_branch_likes_branch_user'
    ) THEN
        ALTER TABLE branch_likes
            ADD CONSTRAINT uq_branch_likes_branch_user
            UNIQUE (branch_id, user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'branch_likes'::regclass
          AND conname = 'fk_branch_likes_branch'
    ) THEN
        ALTER TABLE branch_likes
            ADD CONSTRAINT fk_branch_likes_branch
            FOREIGN KEY (branch_id) REFERENCES branches(id);
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'branch_likes'::regclass
          AND conname = 'fk_branch_likes_user'
    ) THEN
        ALTER TABLE branch_likes
            ADD CONSTRAINT fk_branch_likes_user
            FOREIGN KEY (user_id) REFERENCES users(id);
    END IF;
END
$$;

CREATE INDEX IF NOT EXISTS idx_branch_likes_branch_id
    ON branch_likes (branch_id);

CREATE INDEX IF NOT EXISTS idx_branch_likes_user_id
    ON branch_likes (user_id);

/* Self-likes are not valid social marks and must not survive reconciliation. */
DELETE FROM leaf_likes AS leaf_like
USING leaves AS leaf
WHERE leaf_like.leaf_id = leaf.id
  AND leaf_like.user_id = leaf.author_id;

DELETE FROM branch_likes AS branch_like
USING branches AS branch
WHERE branch_like.branch_id = branch.id
  AND branch_like.user_id = branch.author_id;

/* Rebuild visible content ratings from the authoritative like rows. */
UPDATE leaves AS leaf
SET rating = (
    SELECT COUNT(*)::INTEGER
    FROM leaf_likes AS leaf_like
    WHERE leaf_like.leaf_id = leaf.id
);

UPDATE branches AS branch
SET rating = (
    SELECT COUNT(*)::INTEGER
    FROM branch_likes AS branch_like
    WHERE branch_like.branch_id = branch.id
);

/* Rebuild Branch comment totals and the authored-comment profile counter. */
UPDATE branches AS branch
SET comments_count = (
    SELECT COUNT(*)::INTEGER
    FROM leaves AS leaf
    WHERE leaf.branch_id = branch.id
);

UPDATE users
SET messages = 0
WHERE messages <> 0;

WITH authored_comments AS (
    SELECT leaf.author_id, COUNT(*) AS comments_count
    FROM leaves AS leaf
    GROUP BY leaf.author_id
)
UPDATE users AS app_user
SET messages = authored_comments.comments_count
FROM authored_comments
WHERE authored_comments.author_id = app_user.id;

/*
 * helpfulMarks is stored in the legacy users.commends column. It is the sum
 * of non-self likes received by all Leaves and Branches authored by the user.
 */
UPDATE users
SET commends = 0
WHERE commends <> 0;

WITH received_likes AS (
    SELECT content_like.author_id, SUM(content_like.likes_count) AS likes_count
    FROM (
        SELECT leaf.author_id, COUNT(*) AS likes_count
        FROM leaf_likes AS leaf_like
        JOIN leaves AS leaf ON leaf.id = leaf_like.leaf_id
        WHERE leaf_like.user_id <> leaf.author_id
        GROUP BY leaf.author_id

        UNION ALL

        SELECT branch.author_id, COUNT(*) AS likes_count
        FROM branch_likes AS branch_like
        JOIN branches AS branch ON branch.id = branch_like.branch_id
        WHERE branch_like.user_id <> branch.author_id
        GROUP BY branch.author_id
    ) AS content_like
    GROUP BY content_like.author_id
)
UPDATE users AS app_user
SET commends = received_likes.likes_count
FROM received_likes
WHERE received_likes.author_id = app_user.id;

ALTER TABLE branches
    ALTER COLUMN comments_count SET DEFAULT 0,
    ALTER COLUMN comments_count SET NOT NULL,
    ALTER COLUMN rating SET DEFAULT 0,
    ALTER COLUMN rating SET NOT NULL;

COMMIT;
