package org.gan.ai.robot.domain.dos;


import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 大文件分片上传记录（每个分片一条记录）
 * 同一 fileMd5 + chunkIndex 唯一，用于支持断点续传（查询已上传分片）与合并校验（是否全部到位）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_file_chunk")
public class FileChunkDO {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 文件 MD5 指纹（前端 spark-md5 增量计算） */
    private String fileMd5;

    /** 分片序号（从 0 开始） */
    private Integer chunkIndex;

    /** 总分片数 */
    private Integer totalChunks;

    /** 原始文件名 */
    private String originalFileName;

    /** 分片暂存路径 */
    private String chunkPath;

    private LocalDateTime createTime;

}
