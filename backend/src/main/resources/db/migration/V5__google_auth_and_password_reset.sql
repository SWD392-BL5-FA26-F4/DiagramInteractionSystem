-- Google-only accounts keep a NULL password; local accounts retain a BCrypt hash.
ALTER TABLE users
    MODIFY COLUMN password_hash VARCHAR(255) NULL,
    ADD COLUMN auth_provider VARCHAR(32) NOT NULL DEFAULT 'LOCAL',
    ADD COLUMN google_subject VARCHAR(255) NULL,
    ADD COLUMN google_access_token LONGTEXT NULL,
    ADD COLUMN google_refresh_token LONGTEXT NULL,
    ADD COLUMN google_token_expires_at TIMESTAMP(6) NULL;

CREATE UNIQUE INDEX uk_users_google_subject ON users (google_subject);

CREATE TABLE password_reset_codes (
    id VARCHAR(255) NOT NULL PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    code_hash VARCHAR(255) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    used_at TIMESTAMP(6) NULL,
    attempts INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_reset_codes_user_created (user_id, created_at),
    INDEX idx_reset_codes_email_created (email, created_at)
);

CREATE TABLE diagram_invitations (
    id VARCHAR(255) NOT NULL PRIMARY KEY,
    diagram_id VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    permission VARCHAR(32) NOT NULL,
    token VARCHAR(255) NOT NULL,
    invited_by_user_id VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    expires_at TIMESTAMP(6) NOT NULL,
    accepted_at TIMESTAMP(6) NULL,
    UNIQUE KEY uk_invitations_diagram_email (diagram_id, email),
    UNIQUE KEY uk_invitations_token (token),
    INDEX idx_invitations_email_status (email, status)
);

-- First Google login is inserted by the auth service. This trigger enforces the
-- required NULL password invariant even if another caller inserts the account.
DROP TRIGGER IF EXISTS trg_users_google_password_null;
CREATE TRIGGER trg_users_google_password_null
BEFORE INSERT ON users
FOR EACH ROW
SET NEW.password_hash = CASE
    WHEN NEW.auth_provider = 'GOOGLE' THEN NULL
    ELSE NEW.password_hash
END;
