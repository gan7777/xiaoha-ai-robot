package org.gan.ai.robot.model.vo.customerService;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

/**
 * 分片上传前检查响应
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChunkUploadCheckRspVO {

    /**
     * 是否秒传：true 表示服务器已存在相同 MD5 的文件，无需再传任何分片
     */
    private Boolean instantUpload;

    /**
     * 秒传命中时返回已存在的文件记录 ID
     */
    private Long mdStorageId;

    /**
     * 已上传的分片序号集合（断点续传：前端只补传缺失的分片）
     */
    private Set<Integer> uploadedChunkIndexes;
}
