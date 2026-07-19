BEGIN;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM users
        GROUP BY LOWER(BTRIM(username))
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Cannot add case-insensitive username uniqueness: duplicate usernames exist';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM users
        GROUP BY LOWER(BTRIM(email))
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Cannot normalize email addresses: duplicate emails exist';
    END IF;
END
$$;

UPDATE users
SET username = BTRIM(username)
WHERE username <> BTRIM(username);

UPDATE users
SET email = LOWER(BTRIM(email))
WHERE email <> LOWER(BTRIM(email));

CREATE UNIQUE INDEX IF NOT EXISTS uq_users_username_ci
    ON users (LOWER(username));

CREATE UNIQUE INDEX IF NOT EXISTS uq_users_email_ci
    ON users (LOWER(email));

COMMIT;
