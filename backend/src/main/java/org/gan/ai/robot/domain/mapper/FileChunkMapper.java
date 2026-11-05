package org.gan.ai.robot.domain.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.gan.ai.robot.domain.dos.FileChunkDO;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public interface FileChunkMapper extends BaseMapper<FileChunkDO> {

    /**
     * 查询某个文件已上传的分片序号集合（断点续传：前端跳过这些分片，只补传缺失的）
     */
    default Set<Integer> selectUploadedChunkIndexes(String fileMd5) {
        LambdaQueryWrapper<FileChunkDO> wrapper = Wrappers.<FileChunkDO>lambdaQuery()
                .eq(FileChunkDO::getFileMd5, fileMd5);
        List<FileChunkDO> chunkDOS = selectList(wrapper);
        return chunkDOS.stream()
                .map(FileChunkDO::getChunkIndex)
                .collect(Collectors.toSet());
    }

    /**
     * 查询某个文件已上传的分片总数（合并前校验是否全部到位）
     */
    default Long countUploadedChunks(String fileMd5) {
        LambdaQueryWrapper<FileChunkDO> wrapper = Wrappers.<FileChunkDO>lambdaQuery()
                .eq(FileChunkDO::getFileMd5, fileMd5);
        return selectCount(wrapper);
    }

    /**
     * 查询某个文件全部分片记录（按序号排序，合并时使用）
     */
    default List<FileChunkDO> selectAllChunksOrderByIndex(String fileMd5) {
        LambdaQueryWrapper<FileChunkDO> wrapper = Wrappers.<FileChunkDO>lambdaQuery()
                .eq(FileChunkDO::getFileMd5, fileMd5)
                .orderByAsc(FileChunkDO::getChunkIndex);
        return selectList(wrapper);
    }

    /**
     * 删除某个文件的全部分片记录（合并完成后清理）
     */
    default int deleteByFileMd5(String fileMd5) {
        LambdaQueryWrapper<FileChunkDO> wrapper = Wrappers.<FileChunkDO>lambdaQuery()
                .eq(FileChunkDO::getFileMd5, fileMd5);
        return delete(wrapper);
    }
}
