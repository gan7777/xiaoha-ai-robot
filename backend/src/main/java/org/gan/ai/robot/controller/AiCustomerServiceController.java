package org.gan.ai.robot.controller;


import cn.hutool.ai.core.AIService;
import com.google.common.collect.Lists;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

import org.gan.ai.robot.advisor.CustomStreamLoggerAndMessage2DBAdvisor;
import org.gan.ai.robot.advisor.CustomerServiceAdvisor;
import org.gan.ai.robot.advisor.GuardrailAdvisor;
import org.gan.ai.robot.aspect.ApiOperationLog;
import org.gan.ai.robot.domain.mapper.ChatMessageMapper;
import org.gan.ai.robot.model.vo.AIResponse;
import org.gan.ai.robot.model.vo.AiChatReqVO;
import org.gan.ai.robot.model.vo.customerService.*;
import org.gan.ai.robot.service.CustomerService;
import org.gan.ai.robot.utils.PageResponse;
import org.gan.ai.robot.utils.Response;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.util.List;


@RestController
@RequestMapping("/customer-service")
@Slf4j
public class AiCustomerServiceController {

    @Resource
    private CustomerService customerService;


    @Resource
    private VectorStore vectorStore;

    @Resource
    private ChatMessageMapper chatMessageMapper;

    @Resource
    private TransactionTemplate transactionTemplate;


    @Value("${spring.ai.openai.base-url}")
    private String baseUrl;
    @Value("${spring.ai.openai.api-key}")
    private String apiKey;
    @Value("${customer-service.model}")
    private String model;
    @Value("${customer-service.temperature}")
    private Double temperature;

    /**
     * Micrometer 指标注册表（Actuator 自动配置），用于客服对话调用计数
     */
    @Resource
    private MeterRegistry meterRegistry;


    /**
     * 问答 MD 文件上传
     * @param file
     * @return
     */
    @PostMapping(value = "/md/upload",consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Response<?> uploadMarkdownFile(@RequestParam(value = "file") MultipartFile file){
        return customerService.uploadMarkdownFile(file);
    }

    @PostMapping("/md/delete")
    @ApiOperationLog(description = "删除 Markdown 问答文件")
    public Response<?> deleteMarkdownFile(@RequestBody @Validated DeleteMarkdownFileReqVO deleteMarkdownFileReqVO){
        return customerService.deleteMarkdownFile(deleteMarkdownFileReqVO);
    }


    @PostMapping("/md/list")
    @ApiOperationLog(description = "Markdown 问答文件分页查询")
    public PageResponse<FindMarkdownFilePageListRspVO> findMarkdownFilePageList(@RequestBody @Validated FindMarkdownFilePageListReqVO findMarkdownFilePageListReqVO) {
        return customerService.findMarkdownFilePageList(findMarkdownFilePageListReqVO);
    }

    @PostMapping("/md/update")
    @ApiOperationLog(description = "修改 Markdown 问答文件信息")
    public Response<?> updateMarkdownFile(@RequestBody @Validated UpdateMarkdownFileReqVO updateMarkdownFileReqVO) {
        return customerService.updateMarkdownFile(updateMarkdownFileReqVO);
    }


    @PostMapping("/file/check")
    @ApiOperationLog(description = "检查文件是否存在")
    public Response<CheckFileRspVO> checkFile(@RequestBody @Validated CheckFileReqVO checkFileReqVO) {
        return customerService.checkFile(checkFileReqVO);
    }

    @PostMapping("/file/upload-chunk")
//    @ApiOperationLog(description = "文件分片上传")
    public Response<?> uploadChunk(@ModelAttribute UploadChunkReqVO uploadChunkReqVO) {
        return customerService.uploadChunk(uploadChunkReqVO);
    }

    @PostMapping("/file/merge-chunk")
    @ApiOperationLog(description = "文件分片合并")
    public Response<?> mergeChunk(@RequestBody @Validated MergeChunkReqVO mergeChunkReqVO) {
        return customerService.mergeChunk(mergeChunkReqVO);
    }

    /**
     * 流式对话
     * @return
     */
    @PostMapping(value = "/chat/completion",produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ApiOperationLog(description = "AI 智能客服对话")
    public Flux<AIResponse> chat(@RequestBody @Validated AiCustomerServiceChatReqVO chatReqVO){
        // 用户消息
       String userMessage=chatReqVO.getMessage();

        // 自定义业务指标：客服对话调用计数（可通过 /actuator/metrics/xiaoha.chat.request.total 查询）
        meterRegistry.counter("xiaoha.chat.request.total",
                "endpoint", "customer-service").increment();

        // 构建 ChatModel
        ChatModel chatModel= OpenAiChatModel.builder()
                .options(OpenAiChatOptions.builder()
                        .baseUrl(baseUrl)
                        .apiKey(apiKey)
                        .model(model)
                        .build())
                .build();

        // 动态设置调用的模型名称、温度值
        ChatClient.ChatClientRequestSpec chatClientRequestSpec=ChatClient.create(chatModel)
                .prompt()
                .options(OpenAiChatOptions.builder()
                        .model(model)
                        .temperature(temperature))
                .user(userMessage);

        // Advisor 集合
        List<Advisor> advisors= Lists.newArrayList();

        // 0. 安全护栏 Advisor（最高优先级：敏感词 / Prompt 注入前置拦截，命中不调用大模型）
        advisors.add(new GuardrailAdvisor());

        advisors.add(new CustomerServiceAdvisor(vectorStore));

        // 2. 再添加 日志和入库 Advisor（负责打印日志和保存消息）
        // 注意：这里的 AiChatReqVO 需要把你前端传的 chatReqVO 转换一下
        AiChatReqVO aiChatReqVO = new AiChatReqVO();
        aiChatReqVO.setChatId(chatReqVO.getChatId());
        aiChatReqVO.setMessage(userMessage);

        // 需要注入 ChatMessageMapper 和 TransactionTemplate，假设你在类上已经 @Resource 注入了
        advisors.add(new CustomStreamLoggerAndMessage2DBAdvisor(chatMessageMapper, aiChatReqVO, transactionTemplate));

        // 应用 Advisor 集合
        chatClientRequestSpec.advisors(advisors);

        // 流式输出
        return chatClientRequestSpec
                .stream()
                .content()
                .mapNotNull(text-> AIResponse.builder().v(text).build());
    }
}
