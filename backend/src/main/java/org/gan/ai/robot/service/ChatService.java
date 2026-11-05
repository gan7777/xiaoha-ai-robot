package org.gan.ai.robot.service;


import org.gan.ai.robot.model.vo.*;
import org.gan.ai.robot.utils.PageResponse;
import org.gan.ai.robot.utils.Response;

public interface ChatService {

    Response<NewChatRspVO> newChat(NewChatReqVO newChatReqVO);

    /**
     * 查询历史消息
     * @param findChatHistoryMessagePageListReqVO
     * @return
     */
    PageResponse<FindChatHistoryMessagePageListRspVO> findChatHistoryMessagePageList(FindChatHistoryMessagePageListReqVO findChatHistoryMessagePageListReqVO);

    /**
     * 查询历史对话
     * @param findChatHistoryPageListReqVO
     * @return
     */
    PageResponse<FindChatHistoryPageListRspVO> findChatHistoryPageList(FindChatHistoryPageListReqVO findChatHistoryPageListReqVO);


    /**
     * 重命名对话摘要
     * @param renameChatReqVO
     * @return
     */
    Response<?> renameChatSummary(RenameChatReqVO renameChatReqVO);

    /**
     * 删除对话
     * @param deleteChatReqVO
     * @return
     */
    Response<?> deleteChat(DeleteChatReqVO deleteChatReqVO);


    // 🌟 新增的方法：保存对话消息
    /**
     * 保存对话消息
     * @param chatId 会话 UUID
     * @param role 角色（"user" 或 "assistant"）
     * @param content 消息内容
     */
    void saveMessage(String chatId, String role, String content);
}
