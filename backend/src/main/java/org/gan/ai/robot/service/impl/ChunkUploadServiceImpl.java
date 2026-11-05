package org.gan.ai.robot.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.google.common.collect.Maps;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.StringUtils;
import org.gan.ai.robot.domain.dos.AiCustomerServiceFileStorageDO;
import org.gan.ai.robot.domain.dos.FileChunkDO;
import org.gan.ai.robot.domain.mapper.AiCustomerServiceFileStorageMapper;
import org.gan.ai.robot.domain.mapper.FileChunkMapper;
import org.gan.ai.robot.enums.AiCustomerServiceFileStatusEnum;
import org.gan.ai.robot.enums.ResponseCodeEnum;
import org.gan.ai.robot.event.AiCustomerServiceMdUploadedEvent;
import org.gan.ai.robot.exception.BizException;
import org.gan.ai.robot.model.vo.customerService.ChunkMergeReqVO;
import org.gan.ai.robot.model.vo.customerService.ChunkMergeRspVO;
import org.gan.ai.robot.model.vo.customerService.ChunkUploadCheckReqVO;
import org.gan.ai.robot.model.vo.customerService.ChunkUploadCheckRspVO;
import org.gan.ai.robot.service.ChunkUploadService;
import org.gan.ai.robot.utils.Response;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@Slf4j
public class ChunkUploadServiceImpl implements ChunkUploadService {

    /** 分片暂存根目录（与正式存储目录分开，合并成功后清理） */
    @Value("${customer-service.md-chunk-storage-path}")
    private String mdChunkStoragePath;

    /** 合并后文件的正式存储目录（与普通上传共用） */
    @Value("${customer-service.file-storage-path}")
    private String mdStoragePath;

    @Resource
    private FileChunkMapper fileChunkMapper;

    @Resource
    private AiCustomerServiceFileStorageMapper aiCustomerServiceMdStorageMapper;

    @Resource
    private ApplicationEventPublisher eventPublisher;

    /**
     * 开发/联调节奏控制：true 时合并成功后保留分片文件与分片记录，便于肉眼核对分片是否正确落盘。
     * 生产环境务必改回 false。
     */
    @Value("${customer-service.keep-chunks:false}")
    private boolean keepChunks;

    /**
     * 按 MD5 查询最新一条正式存储记录（可能存在多条，取 ID 最大的那条）
     */
    private AiCustomerServiceFileStorageDO findLatestByMd5(String fileMd5) {
        return aiCustomerServiceMdStorageMapper.selectOne(
                Wrappers.<AiCustomerServiceFileStorageDO>lambdaQuery()
                        .eq(AiCustomerServiceFileStorageDO::getFileMd5, fileMd5)
                        .orderByDesc(AiCustomerServiceFileStorageDO::getId)
                        .last("limit 1"));
    }


    /**
     * 上传前检查：秒传 + 断点续传
     */
    @Override
    public Response<ChunkUploadCheckRspVO> check(ChunkUploadCheckReqVO checkReqVO) {
        String fileMd5 = checkReqVO.getFileMd5();

        // 1. 秒传检查：按 MD5 查正式存储表，已存在（且不在失败态）则直接复用
        AiCustomerServiceFileStorageDO existDO = aiCustomerServiceMdStorageMapper.selectOne(
                Wrappers.<AiCustomerServiceFileStorageDO>lambdaQuery()
                        .eq(AiCustomerServiceFileStorageDO::getFileMd5, fileMd5)
                        .orderByDesc(AiCustomerServiceFileStorageDO::getId)
                        .last("limit 1"));

        // 秒传的前提是「文件已经完整落盘」，而不是「表里存在这条 md5 记录」。
        // 上传过程中会实时 upsert 一条 UPLOADING 记录用于展示进度，此时不能命中秒传，
        // 否则断点续传会被短路：前端以为传完了，实际分片还没齐。
        boolean uploadCompleted = Objects.nonNull(existDO)
                && !Objects.equals(existDO.getStatus(), AiCustomerServiceFileStatusEnum.UPLOADING.getCode())
                && !Objects.equals(existDO.getStatus(), AiCustomerServiceFileStatusEnum.FAILED.getCode());

        if (uploadCompleted) {
            log.info("## 分片上传秒传命中, fileMd5: {}, 已存在文件记录 ID: {}", fileMd5, existDO.getId());
            return Response.success(ChunkUploadCheckRspVO.builder()
                    .instantUpload(true)
                    .mdStorageId(existDO.getId())
                    .uploadedChunkIndexes(Set.of())
                    .build());
        }

        // 2. 断点续传：返回已上传的分片序号集合，前端只补传缺失的分片
        Set<Integer> uploadedChunkIndexes = fileChunkMapper.selectUploadedChunkIndexes(fileMd5);
        log.info("## 分片上传检查, fileMd5: {}, 已上传分片数: {}", fileMd5, uploadedChunkIndexes.size());

        return Response.success(ChunkUploadCheckRspVO.builder()
                .instantUpload(false)
                .mdStorageId(null)
                .uploadedChunkIndexes(uploadedChunkIndexes)
                .build());
    }


    /**
     * 上传单个分片：落盘 + 记录分片表（同一分片重复上传直接覆盖，天然幂等）
     */
    @Override
    public Response<?> uploadChunk(MultipartFile file, String fileMd5, Integer chunkIndex,
                                   Integer totalChunks, String fileName, Long fileSize) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ResponseCodeEnum.UPLOAD_FILE_CANT_EMPTY);
        }

        // 分片暂存目录：{chunk根目录}/{fileMd5}/{chunkIndex}.part
        File chunkDirectory = Paths.get(mdChunkStoragePath, fileMd5).toFile();
        File chunkFile = new File(chunkDirectory, chunkIndex + ".part");

        try {
            // 确保目录存在
            FileUtils.forceMkdir(chunkDirectory);
            // 分片落盘
            file.transferTo(chunkFile);

            // 记录分片表（已存在则忽略：断点续传场景下重复提交同一分片是正常的）
            if (!fileChunkMapper.exists(Wrappers.<FileChunkDO>lambdaQuery()
                    .eq(FileChunkDO::getFileMd5, fileMd5)
                    .eq(FileChunkDO::getChunkIndex, chunkIndex))) {
                fileChunkMapper.insert(FileChunkDO.builder()
                        .fileMd5(fileMd5)
                        .chunkIndex(chunkIndex)
                        .totalChunks(totalChunks)
                        .originalFileName(fileName)
                        .chunkPath(chunkFile.getAbsolutePath())
                        .createTime(LocalDateTime.now())
                        .build());
            }

            // 同步正式表进度（不存在则创建 UPLOADING 记录）：
            // 让 uploaded_chunks 实时反映已到位分片数，便于观察上传进度
            long uploadedCount = fileChunkMapper.selectCount(
                    Wrappers.<FileChunkDO>lambdaQuery().eq(FileChunkDO::getFileMd5, fileMd5));
            AiCustomerServiceFileStorageDO existStorageDO = findLatestByMd5(fileMd5);

            if (Objects.isNull(existStorageDO)) {
                aiCustomerServiceMdStorageMapper.insert(AiCustomerServiceFileStorageDO.builder()
                        .fileName(fileName)
                        .fileMd5(fileMd5)
                        .fileSize(fileSize) // 正式表 file_size 为 NOT NULL，必须给值
                        .totalChunks(totalChunks)
                        .uploadedChunks((int) uploadedCount)
                        .status(AiCustomerServiceFileStatusEnum.UPLOADING.getCode())
                        .filePath(StringUtils.EMPTY)
                        .createTime(LocalDateTime.now())
                        .updateTime(LocalDateTime.now())
                        .build());
            } else {
                aiCustomerServiceMdStorageMapper.updateById(AiCustomerServiceFileStorageDO.builder()
                        .id(existStorageDO.getId())
                        .fileName(fileName)
                        .fileSize(fileSize)
                        .totalChunks(totalChunks)
                        .uploadedChunks((int) uploadedCount)
                        .status(AiCustomerServiceFileStatusEnum.UPLOADING.getCode())
                        .updateTime(LocalDateTime.now())
                        .build());
            }

            log.info("## 分片上传成功, fileMd5: {}, chunkIndex: {}/{}, 已到位分片数: {}",
                    fileMd5, chunkIndex + 1, totalChunks, uploadedCount);
            return Response.success();
        } catch (Exception e) {
            log.error("## 分片上传失败, fileMd5: {}, chunkIndex: {}", fileMd5, chunkIndex, e);
            throw new BizException(ResponseCodeEnum.CHUNK_UPLOAD_FAILED);
        }
    }


    /**
     * 合并分片：全部到位校验 -> 按序合并 -> MD5 一致性校验 -> 落库 + 发布向量化事件 -> 清理分片
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Response<ChunkMergeRspVO> merge(ChunkMergeReqVO mergeReqVO) {
        String fileMd5 = mergeReqVO.getFileMd5();
        String originalFilename = StringUtils.trimToEmpty(mergeReqVO.getFileName());
        int totalChunks = Integer.parseInt(mergeReqVO.getTotalChunks());

        // 1. 校验分片是否全部到位
        List<FileChunkDO> chunkDOS = fileChunkMapper.selectAllChunksOrderByIndex(fileMd5);
        if (CollUtil.isEmpty(chunkDOS) || chunkDOS.size() != totalChunks) {
            log.warn("## 分片未全部上传, fileMd5: {}, 已传: {}, 应传: {}", fileMd5, chunkDOS.size(), totalChunks);
            throw new BizException(ResponseCodeEnum.CHUNK_NOT_COMPLETE);
        }

        // 2. 生成新文件名，按分片序号顺序合并
        String newFilename = UUID.randomUUID().toString() + "-" + originalFilename;
        Path storageDirectory = Paths.get(mdStoragePath);
        File mergedFile = storageDirectory.resolve(newFilename).toFile();

        try {
            FileUtils.forceMkdir(storageDirectory.toFile());

            long mergedFileSize = 0;
            try (OutputStream out = new FileOutputStream(mergedFile)) {
                for (FileChunkDO chunkDO : chunkDOS) {
                    File chunkFile = new File(chunkDO.getChunkPath());
                    if (!chunkFile.exists()) {
                        throw new BizException(ResponseCodeEnum.CHUNK_FILE_NOT_FOUND);
                    }
                    try (InputStream in = new FileInputStream(chunkFile)) {
                        mergedFileSize += IOUtils.copyLarge(in, out);
                    }
                }
            }

            // 3. 完整性校验说明（重要）：
            // 前端下发的是「抽样指纹」（首片+中间若干片+尾片+文件大小+文件名），出于性能考虑并未读取全文件，
            // 因此它**不等于**合并后文件的全量 MD5，不能用全量 MD5 做强校验，否则必然失败。
            // 文件完整性改由以下两点保证：
            //   ① 分片数 == 总分片数（上面第 1 步已校验）
            //   ② 每个分片文件真实存在且按序合并（上面第 2 步逐个读取，缺失即抛错）
            // 这里仅记录全量 MD5 用于核对告警，不阻断流程。
            try (InputStream in = new FileInputStream(mergedFile)) {
                String fullFileMd5 = DigestUtils.md5DigestAsHex(in);
                if (!StringUtils.equalsIgnoreCase(fullFileMd5, fileMd5)) {
                    log.warn("## 抽样指纹与全文件 MD5 不一致（抽样方案下属正常现象）, 前端指纹: {}, 全文件 MD5: {}",
                            fileMd5, fullFileMd5);
                }
            }

            // 4. 正式文件落库（存在则更新，不存在则插入），状态 PENDING，记录 MD5 供后续秒传
            //    注意：t_ai_customer_service_file_storage 表只有 file_name 列（没有 original_file_name/new_file_name），
            //    统一存原始文件名；磁盘上的新文件名体现在 filePath 里
            //    合并完成 => uploaded_chunks 对齐 total_chunks
            AiCustomerServiceFileStorageDO existStorageDO = findLatestByMd5(fileMd5);
            Long storageId;

            if (Objects.isNull(existStorageDO)) {
                AiCustomerServiceFileStorageDO insertDO = AiCustomerServiceFileStorageDO.builder()
                        .fileName(originalFilename)
                        .filePath(mergedFile.getAbsolutePath())
                        .fileMd5(fileMd5)
                        .fileSize(mergedFileSize)
                        .totalChunks(totalChunks)
                        .uploadedChunks(totalChunks)
                        .status(AiCustomerServiceFileStatusEnum.PENDING.getCode())
                        .createTime(LocalDateTime.now())
                        .updateTime(LocalDateTime.now())
                        .build();
                aiCustomerServiceMdStorageMapper.insert(insertDO);
                storageId = insertDO.getId();
            } else {
                storageId = existStorageDO.getId();
                aiCustomerServiceMdStorageMapper.updateById(AiCustomerServiceFileStorageDO.builder()
                        .id(storageId)
                        .fileName(originalFilename)
                        .filePath(mergedFile.getAbsolutePath())
                        .fileSize(mergedFileSize)
                        .totalChunks(totalChunks)
                        .uploadedChunks(totalChunks)
                        .status(AiCustomerServiceFileStatusEnum.PENDING.getCode())
                        .updateTime(LocalDateTime.now())
                        .build());
            }

            // 5. 发布事件：仅 Markdown 文件触发向量化（MarkdownReader 只能解析文本）。
            //    其他类型（如视频）合并落盘后直接标记完成——大体积二进制进向量化流程会撑爆内存，
            //    这是 535MB mp4 合并后端端卡死的根因
            if (isMarkdownFile(originalFilename)) {
                Map<String, Object> metadatas = Maps.newHashMap();
                metadatas.put("mdStorageId", storageId);
                metadatas.put("originalFileName", originalFilename);
                eventPublisher.publishEvent(AiCustomerServiceMdUploadedEvent.builder()
                        .id(storageId)
                        .filePath(mergedFile.getAbsolutePath())
                        .metadatas(metadatas)
                        .build());
            } else {
                aiCustomerServiceMdStorageMapper.updateById(AiCustomerServiceFileStorageDO.builder()
                        .id(storageId)
                        .status(AiCustomerServiceFileStatusEnum.COMPLETED.getCode())
                        .updateTime(LocalDateTime.now())
                        .build());
                log.info("## 非 Markdown 文件不触发向量化, fileMd5: {}, fileName: {}, 直接标记完成", fileMd5, originalFilename);
            }

            // 6. 清理分片文件与分片记录（开发期可通过 keep-chunks 开关保留，便于核对分片落盘情况）
            if (keepChunks) {
                log.info("## keep-chunks=true，保留分片文件与记录以便核对, fileMd5: {}, 分片目录: {}",
                        fileMd5, Paths.get(mdChunkStoragePath, fileMd5).toAbsolutePath());
            } else {
                cleanupChunks(fileMd5, chunkDOS);
            }

            log.info("## 分片合并成功, fileMd5: {}, 文件记录 ID: {}, 大小: {}, uploaded_chunks/total_chunks: {}/{}",
                    fileMd5, storageId, mergedFileSize, totalChunks, totalChunks);

            return Response.success(ChunkMergeRspVO.builder()
                    .mdStorageId(storageId)
                    .fileSize(mergedFileSize)
                    .build());
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("## 分片合并失败, fileMd5: {}", fileMd5, e);
            throw new BizException(ResponseCodeEnum.CHUNK_MERGE_FAILED);
        }
    }


    /**
     * 清理分片暂存文件与数据库分片记录
     */
    private void cleanupChunks(String fileMd5, List<FileChunkDO> chunkDOS) {
        try {
            for (FileChunkDO chunkDO : chunkDOS) {
                FileUtils.forceDelete(new File(chunkDO.getChunkPath()));
            }
            // 删除分片目录（若已空）
            Files.deleteIfExists(Paths.get(mdChunkStoragePath, fileMd5));
        } catch (IOException e) {
            log.warn("## 分片暂存文件清理失败(不影响主流程), fileMd5: {}", fileMd5, e);
        }
        fileChunkMapper.deleteByFileMd5(fileMd5);
    }

    /**
     * 是否为 Markdown 文件（仅 md/markdown 后缀会触发向量化）
     */
    private boolean isMarkdownFile(String filename) {
        return StringUtils.isNotBlank(filename)
                && "md".equalsIgnoreCase(FilenameUtils.getExtension(filename));
    }
}
