package org.gan.ai.robot.service;

import org.gan.ai.robot.model.vo.customerService.ChunkMergeReqVO;
import org.gan.ai.robot.model.vo.customerService.ChunkMergeRspVO;
import org.gan.ai.robot.model.vo.customerService.ChunkUploadCheckReqVO;
import org.gan.ai.robot.model.vo.customerService.ChunkUploadCheckRspVO;
import org.gan.ai.robot.utils.Response;
import org.springframework.web.multipart.MultipartFile;

/**
 * 大文件分片上传服务
 *
 * 完整流程（与前端 src/utils/chunkUpload.js 配合）：
 * 1. check    —— 秒传检查：MD5 已存在直接返回文件记录；同时返回已传分片序号，支持断点续传
 * 2. upload   —— 分片上传：前端并发 3 片提交，单片失败自动重试 3 次
 * 3. merge    —— 合并：校验分片全部到位 → 按序合并 → MD5 完整性校验 → 复用已有的
 *                AiCustomerServiceMdUploadedEvent 事件触发异步向量化（Spring Event + 状态机）
 */
public interface ChunkUploadService {

    /**
     * 上传前检查（秒传 + 断点续传）
     */
    Response<ChunkUploadCheckRspVO> check(ChunkUploadCheckReqVO checkReqVO);

    /**
     * 上传单个分片
     *
     * @param file        分片二进制数据
     * @param fileMd5     文件 MD5 指纹
     * @param chunkIndex  分片序号（从 0 开始）
     * @param totalChunks 总分片数
     * @param fileName    原始文件名
     * @param fileSize    整个文件的总大小（字节）。
     *                    t_ai_customer_service_file_storage.file_size 属于 NOT NULL 列，
     *                    而上传阶段就要往正式表写入「上传中」的进度记录，因此必须传文件总大小。
     */
    Response<?> uploadChunk(MultipartFile file, String fileMd5, Integer chunkIndex,
                            Integer totalChunks, String fileName, Long fileSize);

    /**
     * 合并分片：全部到位校验 + 按序合并 + MD5 一致性校验 + 触发异步向量化
     */
    Response<ChunkMergeRspVO> merge(ChunkMergeReqVO mergeReqVO);
}
