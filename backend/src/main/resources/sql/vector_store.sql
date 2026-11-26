-- ============================================================
-- PGVector 向量存储建表 + HNSW 索引脚本
-- 与 application-dev.yaml 中 spring.ai.vectorstore.pgvector 配置一一对应：
--   table-name:    t_vector_store
--   dimensions:    1536（text-embedding-v1 输出维度）
--   distance-type: cosine_distance -> 索引算子 vector_cosine_ops
--   index-type:    hnsw
-- 说明：本项目初始化时手动执行本脚本建表建索引（未开 initialize-schema），
--       收录进仓库以保证"文档描述 = 代码可验证"。
-- ============================================================

-- 1. 安装 pgvector 扩展
CREATE EXTENSION IF NOT EXISTS vector;

-- 2. 建向量表（结构遵循 Spring AI PgVectorStore 约定）
CREATE TABLE IF NOT EXISTS t_vector_store (
    id        uuid DEFAULT gen_random_uuid() PRIMARY KEY,
    content   text,                -- 文档原文（切分后的 chunk）
    metadata  jsonb,               -- 元数据：mdStorageId、文件名等，用于按文档过滤/删除向量
    embedding vector(1536)         -- DashScope text-embedding-v1，1536 维
);

-- 3. HNSW 近似最近邻索引
--    m=16 / ef_construction=64 为 pgvector 默认值：
--    m 越大图越稠密（召回率↑、内存与建索引时间↑）；
--    ef_construction 越大建索引质量越高（建索引越慢）。
--    查询端 ef_search 未显式设置，使用 pgvector 默认 40。
--    知识库当前为万级 chunk 量级，默认参数在召回率与延迟间已够用，
--    后续文档量上到十万级再考虑调大 m 或改用分区。
CREATE INDEX IF NOT EXISTS t_vector_store_hnsw_idx
    ON t_vector_store
    USING hnsw (embedding vector_cosine_ops)
    WITH (m = 16, ef_construction = 64);
