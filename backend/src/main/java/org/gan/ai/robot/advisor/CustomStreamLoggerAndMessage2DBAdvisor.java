package org.gan.ai.robot.advisor;


import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.gan.ai.robot.domain.dos.ChatMessageDO;
import org.gan.ai.robot.domain.mapper.ChatMessageMapper;
import org.gan.ai.robot.model.vo.AiChatReqVO;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.transaction.support.TransactionTemplate;
import reactor.core.publisher.Flux;
import reactor.core.publisher.SignalType;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

@Slf4j
public class CustomStreamLoggerAndMessage2DBAdvisor implements StreamAdvisor {

    /**
     * 生成状态：流式正常完成
     */
    public static final int STATUS_COMPLETED = 1;

    /**
     * 生成状态：中断/异常（模型报错、用户断开连接），内容可能不完整，前端需给出提示
     */
    public static final int STATUS_INTERRUPTED = 0;

    private final ChatMessageMapper chatMessageMapper;
    private final AiChatReqVO aiChatReqVO;
    private final TransactionTemplate transactionTemplate;



    @Override
    public int getOrder(){
        return 99;
    }

    @Override
    public String getName(){
        return this.getClass().getSimpleName();
    }



    public CustomStreamLoggerAndMessage2DBAdvisor(ChatMessageMapper chatMessageMapper,AiChatReqVO aiChatReqVO,TransactionTemplate transactionTemplate){
        this.chatMessageMapper=chatMessageMapper;
        this.aiChatReqVO=aiChatReqVO;
        this.transactionTemplate=transactionTemplate;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {
        // 对话 UUID
        String chatUuid=aiChatReqVO.getChatId();

        // 用户消息
        String userMessage=aiChatReqVO.getMessage();


        Flux<ChatClientResponse> chatClientResponseFlux=streamAdvisorChain.nextStream(chatClientRequest);

        // 创建 AI 流式推理过程容器（线程安全）
        AtomicReference<String> fullReasoning = new AtomicReference<>("");
        // 记录上一帧已打印的推理长度，用于打印本帧增量
        int[] printedReasoningLen = {0};


        // 创建 AI 流式回答聚合容器（线程安全）
        AtomicReference<StringBuilder> fullContent=new AtomicReference<>(new StringBuilder());

        // 保证重复订阅场景下用户消息不会被重复入库
        AtomicBoolean userMsgSaved = new AtomicBoolean(false);

        // 返回处理后的流
        return chatClientResponseFlux
                // 订阅瞬间先把用户提问落库：不等 AI 回答结束，避免整轮对话丢失
                .doOnSubscribe(subscription -> insertUserMessage(chatUuid, userMessage, userMsgSaved))
                .doOnNext(response->{
                    // getResult() 为 null 时，直接跳过
                    if(response.chatResponse()==null || response.chatResponse().getResult()==null){
                        return;
                    }

                    // 获取 AI 回复的消息
                    AssistantMessage message = response.chatResponse().getResult().getOutput();

                    // 获取推理内容（累积值）
                    Object reasoningObj = message.getMetadata().get("reasoningContent");
                    String reasoningChunk = reasoningObj != null ? reasoningObj.toString() : "";

                    // 逐块收集内容
                    String chunk=response.chatResponse().getResult().getOutput().getText();

                    log.info("## chunk:{}",chunk);

                    if (StringUtils.isNotBlank(reasoningChunk)) {
                        // 仅打印本帧新增的增量部分
                        if (reasoningChunk.length() > printedReasoningLen[0]) {
                            log.info("## reasoning chunk: {}", reasoningChunk.substring(printedReasoningLen[0]));
                            printedReasoningLen[0] = reasoningChunk.length();
                        }
                        // 累积值直接覆盖，最终保留完整推理
                        fullReasoning.set(reasoningChunk);
                    }


                    // 若 chunk 块不为空，则追加到 fullContent 中
                    if(chunk!=null){
                        fullContent.get().append(chunk);
                    }
                })
                .doOnError(error->{
                    // 出错时打印已收集的部分（真正的落库交给 doFinally 兜底）
                    String partiaResponse=fullContent.get().toString();
                    log.error("## Stream 流出现错误，已收集回答如下: {}",partiaResponse,error);
                })
                /*
                 * 统一收口落库：
                 * doFinally 在流终止时必定触发一次（正常完成 / 出错 / 用户取消 都会进来），
                 * 因此即便模型报错或用户中途断开，已生成的那部分回答也不会丢。
                 */
                .doFinally(signalType -> {
                    String completeReasoning = fullReasoning.get();
                    String completeResponse = fullContent.get().toString();

                    log.info("\n==== FULL Reasoning RESPONSE ====\n{}\n========================", completeReasoning);
                    log.info("\\n==== FULL AI RESPONSE ====\\n{}\\n========================", completeResponse);

                    insertAssistantMessage(chatUuid, completeResponse, completeReasoning, signalType);
                });
    }

    /**
     * 用户消息独立入库。
     * 与 AI 回答拆成两个事务：即便后续 AI 落库失败，用户说过的话也不会被回滚掉。
     */
    private void insertUserMessage(String chatUuid, String userMessage, AtomicBoolean userMsgSaved) {
        if (StringUtils.isBlank(userMessage) || !userMsgSaved.compareAndSet(false, true)) {
            return;
        }

        executeInTransaction(() -> chatMessageMapper.insert(ChatMessageDO.builder()
                .chatUuid(chatUuid)
                .content(userMessage)
                .role(MessageType.USER.getValue())
                .createTime(LocalDateTime.now())
                .status(STATUS_COMPLETED)
                .build()));
    }

    /**
     * AI 回答落库。
     * 只有流正常结束才标记 STATUS_COMPLETED；中止/异常一律标记 STATUS_INTERRUPTED，
     * 这样前端渲染历史时能对「半截回答」给出明确提示，而不是让用户以为它是完整答案。
     */
    private void insertAssistantMessage(String chatUuid, String completeResponse,
                                        String completeReasoning, SignalType signalType) {
        if (StringUtils.isBlank(completeResponse)) {
            log.warn("## Stream 终止但未收到任何正文内容, signalType={}, 本次不落库 AI 消息", signalType);
            return;
        }

        int status = SignalType.ON_COMPLETE.equals(signalType) ? STATUS_COMPLETED : STATUS_INTERRUPTED;
        if (STATUS_INTERRUPTED == status) {
            log.warn("## Stream 非正常终止, signalType={}, 已将已生成的部分内容落库并标记为中断", signalType);
        }

        executeInTransaction(() -> chatMessageMapper.insert(ChatMessageDO.builder()
                .chatUuid(chatUuid)
                .content(completeResponse)
                .role(MessageType.ASSISTANT.getValue())
                .createTime(LocalDateTime.now())
                .reasoningContent(completeReasoning)// 推理内容
                .status(status)
                .build()));
    }

    /**
     * 编程式事务执行，失败只回滚本次落库动作、吞掉异常，避免污染流的终止信号
     */
    private void executeInTransaction(Supplier<Object> action) {
        transactionTemplate.execute(status -> {
            try {
                return action.get();
            } catch (Exception ex) {
                status.setRollbackOnly();// 标记事务为回滚
                log.error("## 流式消息落库失败", ex);
            }
            return null;
        });
    }
}
