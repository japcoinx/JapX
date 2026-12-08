-- JapX production security: deactivate publicly documented demo accounts.
-- Preserve all existing users and data.

UPDATE users
SET
    account_status = 'DEACTIVATED',
    deactivated_at = COALESCE(deactivated_at, CURRENT_TIMESTAMP),
    updated_at = CURRENT_TIMESTAMP
WHERE LOWER(email) IN (
    'admin@gmail.com',
    'user@gmail.com'
)
AND account_status = 'ACTIVE';

UPDATE refresh_tokens
SET
    revoked = TRUE
WHERE user_id IN (
    SELECT id
    FROM users
    WHERE LOWER(email) IN (
        'admin@gmail.com',
        'user@gmail.com'
    )
)
AND revoked = FALSE;
