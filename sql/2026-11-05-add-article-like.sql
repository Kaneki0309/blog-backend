-- 2026-11-05 点赞功能
-- 执行库：blog_db

CREATE TABLE IF NOT EXISTS t_article_like (
    id          BIGINT   NOT NULL AUTO_INCREMENT,
    article_id  BIGINT   NOT NULL,
    user_id     BIGINT   NOT NULL,
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_article_user (article_id, user_id),
    KEY idx_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

ALTER TABLE t_article
    ADD COLUMN like_count INT NOT NULL DEFAULT 0;
