package org.gan.ai.robot.model.vo.customerService;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 分片合并请求
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChunkMergeReqVO {

    /** 文件 MD5 指纹 */
    @NotBlank(message = "文件 MD5 不能为空")
    private String fileMd5;

    /** 原始文件名 */
    @NotBlank(message = "文件名不能为空")
    private String fileName;

    /** 总分片数（后端以此为据校验是否全部到位） */
    @NotBlank(message = "总分片数不能为空")
    private String totalChunks;
}
