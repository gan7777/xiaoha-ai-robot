package org.gan.ai.robot.model.vo.customerService;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 分片合并响应
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChunkMergeRspVO {

    /** 合并后的文件记录 ID（t_ai_customer_service_md_storage 主键） */
    private Long mdStorageId;

    /** 合并后的文件大小（字节） */
    private Long fileSize;
}
