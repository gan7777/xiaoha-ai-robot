package org.gan.ai.robot.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;
import org.gan.ai.robot.exception.BaseExceptionInterface;

import java.util.prefs.BackingStoreException;

@Getter
@AllArgsConstructor
public enum ResponseCodeEnum  implements BaseExceptionInterface {

    // ----------- 通用异常状态码 -----------
    SYSTEM_ERROR("10000", "出错啦，后台小哥正在努力修复中..."),
    PARAM_NOT_VALID("10001", "参数错误"),

    // ----------- 业务异常状态码 -----------
    CHAT_NOT_EXISTED("20000", "此对话不存在"),
    UPLOAD_FILE_CANT_EMPTY("20001", "上传文件不能为空"),
    ONLY_SUPPORT_MARKDOWN("20002", "仅支持 Markdown 文件（.md 后缀）"),
    UPLOAD_FILE_FAILED("20003", "文件上传失败"),
    MARKDOWN_FILE_NOT_FOUND("20004", "Markdown 问答文件不存在"),
    MARKDOWN_FILE_CANT_DELETE("20005", "正在处理中的 Markdown 问答文件，不允许删除"),
    MERGE_CHUNK_NOT_FOUND("20006", "合并的分片文件不存在"),
    CHUNK_NUM_NOT_COMPLETE("20007", "分片数量不完整"),


    // ----------- 分片上传异常状态码 -----------
    CHUNK_UPLOAD_FAILED("20006", "分片上传失败"),
    CHUNK_NOT_COMPLETE("20007", "分片未全部上传，无法合并"),
    CHUNK_MERGE_FAILED("20008", "分片合并失败"),
    CHUNK_FILE_MD5_MISMATCH("20009", "合并后文件校验不一致，请重新上传"),
    CHUNK_FILE_NOT_FOUND("20010", "分片文件不存在或已过期，请重新上传"),
    ;

    // 异常码
    private String errorCode;

    //错误信息
    private String errorMessage;


}
