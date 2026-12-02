package org.gan.ai.robot.controller;

import com.google.common.collect.Lists;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.gan.ai.robot.advisor.CustomChatMemoryAdvisor;
import org.gan.ai.robot.advisor.CustomStreamLoggerAndMessage2DBAdvisor;
import org.gan.ai.robot.advisor.GuardrailAdvisor;
import org.gan.ai.robot.advisor.NetworkSearchAdvisor;
import org.gan.ai.robot.aspect.ApiOperationLog;
import org.gan.ai.robot.domain.mapper.ChatMessageMapper;
import org.gan.ai.robot.memory.RedisChatMemory;
import org.gan.ai.robot.model.vo.*;
import org.gan.ai.robot.service.ChatService;
import org.gan.ai.robot.service.SearXNGService;
import org.gan.ai.robot.service.SearchResultContentFetcherService;
import org.gan.ai.robot.utils.PageResponse;
import org.gan.ai.robot.utils.Response;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;

@RestController
@RequestMapping("/chat")
@Slf4j
public class ChatController {

    /**
     * 对话记忆保留的历史消息条数
     * 数值越大上下文越完整，但 token 消耗越多，建议 5~10
     */
    private static final int MEMORY_LIMIT = 10;

    @Resource
    private ChatService chatService;

    @Resource
    private ChatClient chatClient;

    @Resource
    private ChatMessageMapper chatMessageMapper;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private SearXNGService searXNGService;

    @Resource
    private SearchResultContentFetcherService searchResultContentFetcherService;

    /**
     * Micrometer 指标注册表（Actuator 自动配置），用于对话调用计数
     */
    @Resource
    private MeterRegistry meterRegistry;

    /**
     * Redis 分布式会话记忆（xiaoha.chat.memory=redis 时装配；未开启时为 null，走原 DB 直查口径）
     */
    @Resource
    private ObjectProvider<RedisChatMemory> redisChatMemoryProvider;

    /**
     * 新建对话
     */
    @PostMapping("/new")
    @ApiOperationLog(description = "新建对话")
    public Response<?> newChat(@RequestBody @Validated NewChatReqVO newChatReqVO) {
        return chatService.newChat(newChatReqVO);
    }

    /**
     * 流式对话
     */
    @PostMapping(value = "/completion", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ApiOperationLog(description = "流式对话")
    public Flux<AIResponse> chat(@RequestBody @Validated AiChatReqVO aiChatReqVO) {

        // 用户消息
        String userMessage = aiChatReqVO.getMessage();
        // 模型名称
        String modelName = aiChatReqVO.getModelName();
        // 温度值
        Double temperature = aiChatReqVO.getTemperature();
        // 是否开启联网搜索
        boolean networkSearch = aiChatReqVO.getNetworkSearch();

        // 自定义业务指标：对话调用计数（可通过 /actuator/metrics/xiaoha.chat.request.total 查询）
        meterRegistry.counter("xiaoha.chat.request.total",
                "endpoint", "completion",
                "networkSearch", String.valueOf(networkSearch)).increment();

        // 构建请求
        ChatClient.ChatClientRequestSpec chatClientRequestSpec = chatClient.prompt()
                .options(OpenAiChatOptions.builder()
                        .model(modelName)
                        .temperature(temperature))
                .user(userMessage);

        // Advisor 集合（注意：每个 Advisor 只添加一次）
        List<Advisor> advisors = Lists.newArrayList();

        // 0. 安全护栏 Advisor（最高优先级：敏感词 / Prompt 注入前置拦截，命中不调用大模型）
        advisors.add(new GuardrailAdvisor());

        // 1. 对话记忆 Advisor（无论是否联网，都保留上下文）
        RedisChatMemory redisChatMemory = redisChatMemoryProvider.getIfAvailable();
        if (redisChatMemory != null) {
            // Redis 分布式会话记忆：按 chatId 隔离 + TTL 过期 + DB 读穿透回填
            advisors.add(MessageChatMemoryAdvisor.builder(redisChatMemory)
                    .order(2)
                    .build());
            chatClientRequestSpec = chatClientRequestSpec.advisors(a ->
                    a.param(ChatMemory.CONVERSATION_ID, aiChatReqVO.getChatId()));
        } else {
            // 默认口径：直接查 PostgreSQL 最近 N 条历史
            advisors.add(new CustomChatMemoryAdvisor(chatMessageMapper, aiChatReqVO, MEMORY_LIMIT));
        }

        // 2. 联网搜索 Advisor（可选）
        if (networkSearch) {
            advisors.add(new NetworkSearchAdvisor(searXNGService, searchResultContentFetcherService));
        }

        // 3. 流式日志 + 消息落库 Advisor（只添加一次！）
        advisors.add(new CustomStreamLoggerAndMessage2DBAdvisor(
                chatMessageMapper, aiChatReqVO, transactionTemplate));

        // 应用 Advisor 集合
        chatClientRequestSpec.advisors(advisors);

        // ==================== 流式返回 ====================
        int[] reasoningLen = {0};
        Flux<AIResponse> answerFlux = chatClientRequestSpec
                .stream()
                .chatResponse()
                .mapNotNull(chatResponse -> { // 构建返参 AIResponse
                    // 若 chunk 不包含对话内容，直接跳过
                    if (chatResponse.getResult() == null) {
                        return null;
                    }

                    // 获取 AI 回复的消息
                    AssistantMessage message = chatResponse.getResult().getOutput();

                    // 获取正式回答
                    String text = message.getText();

                    // 获取推理内容（累积值）
                    String reasoningContent = message.getMetadata().get("reasoningContent").toString();

                    // 若推理内容有新增，则下发本帧增量（思考过程）
                    if (reasoningContent.length() > reasoningLen[0]) {
                        String delta = reasoningContent.substring(reasoningLen[0]);
                        reasoningLen[0] = reasoningContent.length();
                        return AIResponse.builder().reasoning(delta).build();
                    }

                    // 推理内容无新增（正式回答阶段），下发正式回答
                    return AIResponse.builder().v(text).build();
                });

        /*
         * 联网搜索场景：NetworkSearchAdvisor 会在 Advisor 链里同步等待
         * 「SearXNG 搜索 + 并发抓取网页正文」全部完成（最多约 7 秒）才开始输出，
         * 这期间 HTTP 连接上一个字节都没有。长时间静默容易被浏览器/代理/系统掐断，
         * 后端下一次写入就会报「你的主机中的软件中止了一个已建立的连接」。
         *
         * 解决：在真正的答案流之前，先推一帧状态事件，让连接立刻有数据流出。
         * 该帧在 Advisor 链之外构造，不会进入落库 Advisor 的内容累积，因此不会污染入库答案。
         */
        if (networkSearch) {
            return Flux.concat(
                    Flux.just(AIResponse.builder().status("searching").build()),
                    answerFlux
            );
        }

        return answerFlux;
    }

    @PostMapping("/message/list")
    @ApiOperationLog(description = "查询对话历史消息")
    public PageResponse<FindChatHistoryMessagePageListRspVO> findChatHistoryMessagePageListRspVOPageResponse(@RequestBody @Validated FindChatHistoryMessagePageListReqVO findChatHistoryMessagePageListReqVO){
        return chatService.findChatHistoryMessagePageList(findChatHistoryMessagePageListReqVO);
    }

    @PostMapping("/list")
    @ApiOperationLog(description = "查询历史对话")
    public PageResponse<FindChatHistoryPageListRspVO> findChatHistoryPageList(@RequestBody @Validated FindChatHistoryPageListReqVO findChatHistoryPageListReqVO){
        return chatService.findChatHistoryPageList(findChatHistoryPageListReqVO);
    }

    @PostMapping("/summary/rename")
    @ApiOperationLog(description = "重命名对话摘要")
    public Response<?> renameChatSummary(@RequestBody @Validated RenameChatReqVO renameChatReqVO){
        return  chatService.renameChatSummary(renameChatReqVO);
    }

    @PostMapping("delete")
    @ApiOperationLog(description = "删除对话")
    public Response<?> deleteChat(@RequestBody @Validated DeleteChatReqVO deleteChatReqVO){
        return chatService.deleteChat(deleteChatReqVO);
    }

}
//04dd0a89-2e0d-4c0f-a23c-78d924b95321