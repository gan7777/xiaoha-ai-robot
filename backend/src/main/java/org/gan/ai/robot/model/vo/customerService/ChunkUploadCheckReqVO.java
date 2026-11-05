package org.gan.ai.robot.model.vo.customerService;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 分片上传前检查请求（秒传 + 断点续传）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChunkUploadCheckReqVO {

    /** 前端计算的文件 MD5 指纹 */
    @NotBlank(message = "文件 MD5 不能为空")
    private String fileMd5;

    /** 原始文件名 */
    @NotBlank(message = "文件名不能为空")
    private String fileName;

    /** 文件总大小（字节） */
    @NotNull(message = "文件大小不能为空")
    private Long fileSize;

    /** 总分片数 */
    @NotNull(message = "总分片数不能为空")
    private Integer totalChunks;
}
