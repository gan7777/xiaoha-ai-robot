-- ============================================================
-- 大文件分片上传（秒传 / 断点续传）相关 DDL
-- 执行库：项目使用的 PostgreSQL 业务库
-- ============================================================

-- 1. 分片记录表：每个已上传分片一条记录
--    用途：断点续传（查询已传分片序号）+ 合并前校验（分片是否全部到位）
CREATE TABLE IF NOT EXISTS t_file_chunk
(
    id                BIGSERIAL PRIMARY KEY,
    file_md5          VARCHAR(64)  NOT NULL COMMENT '文件 MD5 指纹（前端 spark-md5 计算）',
    chunk_index       INT          NOT NULL COMMENT '分片序号（从 0 开始）',
    total_chunks      INT          NOT NULL COMMENT '总分片数',
    original_file_name VARCHAR(255)        COMMENT '原始文件名',
    chunk_path        VARCHAR(512) NOT NULL COMMENT '分片暂存绝对路径',
    create_time       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_file_chunk UNIQUE (file_md5, chunk_index)
);

CREATE INDEX IF NOT EXISTS idx_file_chunk_md5 ON t_file_chunk (file_md5);

-- 2. 正式存储表增加 MD5 列：秒传检查依据（相同指纹的文件直接复用，不再重复上传与向量化）
ALTER TABLE t_ai_customer_service_md_storage
    ADD COLUMN IF NOT EXISTS file_md5 VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_md_storage_file_md5 ON t_ai_customer_service_md_storage (file_md5);

-- 注意：PostgreSQL 的 COMMENT 语法需要单独执行，例如：
-- COMMENT ON COLUMN t_file_chunk.file_md5 IS '文件 MD5 指纹（前端 spark-md5 计算）';
-- 若使用 MySQL，可将上述建表语句中的 COMMENT 内联写法直接使用。
