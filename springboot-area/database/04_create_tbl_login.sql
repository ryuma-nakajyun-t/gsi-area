USE prefdb;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS tbl_login_user (
    username VARCHAR(50) NOT NULL COMMENT 'ログインユーザー名',
    password VARCHAR(100) NOT NULL COMMENT 'BCryptでハッシュ化したパスワード',
    enabled BOOLEAN NOT NULL DEFAULT TRUE COMMENT 'ログイン可能フラグ',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'レコード作成日時',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT 'レコード最終更新日時',
    PRIMARY KEY (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='ログインユーザー';

CREATE TABLE IF NOT EXISTS tbl_login_authority (
    username VARCHAR(50) NOT NULL COMMENT 'ログインユーザー名',
    authority VARCHAR(50) NOT NULL COMMENT 'Spring Securityロール',
    PRIMARY KEY (username, authority),
    CONSTRAINT fk_login_authority_user
        FOREIGN KEY (username)
        REFERENCES tbl_login_user (username)
        ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='ログインユーザーの権限';

INSERT INTO tbl_login_user (username, password, enabled)
VALUES (
    'admin',
    '$2a$10$D2PMh9VSCbY9g92rhPk84Ok3yDEWRtdXeM0uV2H48F.teUpcbUL7y',
    TRUE
) 
ON DUPLICATE KEY UPDATE
    password = VALUES(password),
    enabled = TRUE;

INSERT IGNORE INTO tbl_login_authority (username, authority)
VALUES ('admin', 'ROLE_USER');
