package org.gan.ai.robot.controller;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.gan.ai.robot.aspect.ApiOperationLog;
import org.gan.ai.robot.model.vo.customerService.ChunkMergeReqVO;
import org.gan.ai.robot.model.vo.customerService.ChunkUploadCheckReqVO;
import org.gan.ai.robot.service.ChunkUploadService;
import org.gan.ai.robot.utils.Response;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 大文件分片上传（秒传 / 断点续传 / 分片合并）
 *
 * 前端配合流程见 src/utils/chunkUpload.js：
 *   1. POST /md/chunk/check  —— 秒传检查 + 已传分片查询
 *   2. POST /md/chunk/upload —— 分片上传（前端并发 3 片、单片重试 3 次）
 *   3. POST /md/chunk/merge  —— 全部到位后合并，触发异步向量化
 */
@RestController
@RequestMapping("/customer-service")
@Slf4j
public class ChunkUploadController {

    @Resource
    private ChunkUploadService chunkUploadService;


    /**
     * 上传前检查：秒传（MD5 命中直接复用）+ 断点续传（返回已上传分片序号）
     */
    @PostMapping("/md/chunk/check")
    @ApiOperationLog(description = "分片上传前检查（秒传+断点续传）")
    public Response<?> check(@RequestBody @Validated ChunkUploadCheckReqVO checkReqVO) {
        return chunkUploadService.check(checkReqVO);
    }

    /**
     * 上传单个分片
     */
    @PostMapping(value = "/md/chunk/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Response<?> uploadChunk(@RequestParam(value = "file") MultipartFile file,
                                   @RequestParam(value = "fileMd5") String fileMd5,
                                   @RequestParam(value = "chunkIndex") Integer chunkIndex,
                                   @RequestParam(value = "totalChunks") Integer totalChunks,
                                   @RequestParam(value = "fileName") String fileName,
                                   @RequestParam(value = "fileSize", required = false, defaultValue = "0") Long fileSize) {
        return chunkUploadService.uploadChunk(file, fileMd5, chunkIndex, totalChunks, fileName, fileSize);
    }

    /**
     * 合并全部分片：完整性校验 + MD5 一致性校验 + 触发异步向量化
     */
    @PostMapping("/md/chunk/merge")
    @ApiOperationLog(description = "分片合并并触发向量化")
    public Response<?> merge(@RequestBody @Validated ChunkMergeReqVO mergeReqVO) {
        return chunkUploadService.merge(mergeReqVO);
    }
}
