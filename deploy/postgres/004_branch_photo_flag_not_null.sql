BEGIN;

SELECT pg_advisory_xact_lock(hashtext('rooted:004_branch_photo_flag_not_null'));

LOCK TABLE branches IN SHARE ROW EXCLUSIVE MODE;

UPDATE branches
SET contains_photo = FALSE
WHERE contains_photo IS NULL;

ALTER TABLE branches
    ALTER COLUMN contains_photo SET DEFAULT FALSE,
    ALTER COLUMN contains_photo SET NOT NULL;

COMMIT;
