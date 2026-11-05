package org.gan.ai.robot.service.impl;


import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.gan.ai.robot.domain.dos.ChatDO;
import org.gan.ai.robot.domain.dos.ChatMessageDO;
import org.gan.ai.robot.domain.mapper.ChatMapper;
import org.gan.ai.robot.domain.mapper.ChatMessageMapper;
import org.gan.ai.robot.enums.ResponseCodeEnum;
import org.gan.ai.robot.exception.BizException;
import org.gan.ai.robot.model.vo.*;
import org.gan.ai.robot.service.ChatService;
import org.gan.ai.robot.utils.PageResponse;
import org.gan.ai.robot.utils.Response;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ChatServiceImpl implements ChatService {

    @Resource
    private ChatMapper chatMapper;

    @Resource
    private ChatMessageMapper chatMessageMapper;


    @Override
    public Response<NewChatRspVO> newChat(NewChatReqVO newChatReqVO) {

        // 用户发送的消息
        String message=newChatReqVO.getMessage();

        // 生成对话 UUID
        String uuid= UUID.randomUUID().toString();

        // 截取用户发送的消息，作为对话摘要
        String summary= StringUtils.truncate(message,20);

        // 存储对话记录到数据库中
        chatMapper.insert(ChatDO.builder()
                .summary(summary)
                .uuid(uuid)
                .createTime(LocalDateTime.now())
                .updateTime(LocalDateTime.now())
                .build());

        // 将摘要、UUID 返回给前端
        return Response.success(NewChatRspVO.builder()
                .uuid(uuid)
                .summary(summary)
                .build());
    }

    @Override
    public PageResponse<FindChatHistoryMessagePageListRspVO> findChatHistoryMessagePageList(FindChatHistoryMessagePageListReqVO findChatHistoryMessagePageListReqVO) {
        // 获取当前页、以及每页需要展示的数据数量
        Long current = findChatHistoryMessagePageListReqVO.getCurrent();
        Long size = findChatHistoryMessagePageListReqVO.getSize();
        String chatId = findChatHistoryMessagePageListReqVO.getChatId();

        // 执行分页查询
        Page<ChatMessageDO> chatMessageDOPage = chatMessageMapper.selectPageList(current, size, chatId);

        List<ChatMessageDO> chatMessageDOS = chatMessageDOPage.getRecords();
        // DO 转 VO
        List<FindChatHistoryMessagePageListRspVO> vos = null;
        if (CollUtil.isNotEmpty(chatMessageDOS)) {
            vos = chatMessageDOS.stream()
                    .map(chatMessageDO -> FindChatHistoryMessagePageListRspVO.builder() // 构建返参 VO 实体类
                            .id(chatMessageDO.getId())
                            .chatId(chatMessageDO.getChatUuid())
                            .content(chatMessageDO.getContent())
                            .role(chatMessageDO.getRole())
                            .createTime(chatMessageDO.getCreateTime())
                            .status(chatMessageDO.getStatus())
                            .build())
                    // 升序排序
                    .sorted(Comparator.comparing(FindChatHistoryMessagePageListRspVO::getCreateTime))
                    .collect(Collectors.toList());
        }

        return PageResponse.success(chatMessageDOPage, vos);
    }

    /**
     * 查询历史对话
     *
     * @param findChatHistoryPageListReqVO
     * @return
     */

    @Override
    public PageResponse<FindChatHistoryPageListRspVO> findChatHistoryPageList(FindChatHistoryPageListReqVO findChatHistoryPageListReqVO) {
        // 获取当前页、以及每页需要展示的数据数量
        Long current=findChatHistoryPageListReqVO.getCurrent();
        Long size=findChatHistoryPageListReqVO.getSize();

        // 执行分页查询
        Page<ChatDO> chatDOPage=chatMapper.selectPageList(current,size);

        // 获取查询结果
        List<ChatDO> chatDOS=chatDOPage.getRecords();

        // DO 转 VO
        List<FindChatHistoryPageListRspVO> vos=null;
        if(CollUtil.isNotEmpty(chatDOS)){
            vos=chatDOS.stream()
                    .map(chatDO -> FindChatHistoryPageListRspVO.builder()
                            .id(chatDO.getId())
                            .uuid(chatDO.getUuid())
                            .summary(chatDO.getSummary())
                            .updateTime(chatDO.getUpdateTime())
                            .build())
                    .collect(Collectors.toList());
        }
        return PageResponse.success(chatDOPage,vos);
    }


    /**
     * 重命名对话摘要
     *
     * @param renameChatReqVO
     * @return
     */
    @Override
    public Response<?> renameChatSummary(RenameChatReqVO renameChatReqVO){
        // 对话 ID
        Long chatId=renameChatReqVO.getId();

        // 摘要
        String summary=renameChatReqVO.getSummary();

        // 根据主键 ID 更新摘要
        chatMapper.updateById(ChatDO.builder()
                .id(chatId)
                .summary(summary)
                .build());
        return Response.success();
    }


    public Response<?> deleteChat(DeleteChatReqVO deleteChatReqVO){
        // 对话 UUID
        String uuid=deleteChatReqVO.getUuid();

        // 删除对话
        int count=chatMapper.delete(Wrappers.<ChatDO>lambdaQuery()
                .eq(ChatDO::getUuid,uuid));

        // 如果删除操作影响的行数为 0，说明想要删除的对话不存在
        if(count==0){
            throw new BizException(ResponseCodeEnum.CHAT_NOT_EXISTED);
        }

        // 批量删除对话下的所有消息
        chatMessageMapper.delete(Wrappers.<ChatMessageDO>lambdaQuery()
                .eq(ChatMessageDO::getChatUuid,uuid));

        return Response.success();
    }

    @Override
    public void saveMessage(String chatId, String role, String content) {
        // 使用 Builder 构建实体对象并插入数据库
        chatMessageMapper.insert(ChatMessageDO.builder()
                .chatUuid(chatId)
                .role(role)
                .content(content)
                .createTime(LocalDateTime.now())
                .build());

        log.info("💾 消息已保存到数据库 -> 角色: {}, 会话ID: {}", role, chatId);
    }

}
