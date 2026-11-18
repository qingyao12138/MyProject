-- 第 1 步：建父块表 + 子块加父指针（只动结构，不碰数据）
SET lock_timeout = '10s';

DROP TABLE IF EXISTS document_parents;

CREATE TABLE document_parents (
    id             BIGSERIAL PRIMARY KEY,
    document_id    BIGINT       NOT NULL,
    parent_index   INTEGER      NOT NULL,
    content        TEXT         NOT NULL,
    chapter        VARCHAR(300),
    first_chunk_id BIGINT       NOT NULL,
    chunk_count    INTEGER      NOT NULL,
    char_count     INTEGER      NOT NULL
);

CREATE INDEX idx_parent_document ON document_parents(document_id);
CREATE INDEX idx_parent_first_chunk ON document_parents(first_chunk_id);

ALTER TABLE document_chunks ADD COLUMN IF NOT EXISTS parent_id BIGINT;
CREATE INDEX IF NOT EXISTS idx_chunk_parent ON document_chunks(parent_id);

SELECT '父块表已建' AS status;
