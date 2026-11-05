package org.gan.ai.robot.controller;



import jakarta.annotation.Resource;
import org.gan.ai.robot.model.vo.AIResponse;
import org.gan.ai.robot.service.ChatService;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.http.MediaType;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import org.gan.ai.robot.model.vo.dto.ChatRequest;


import java.util.List;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;




@RestController
@RequestMapping("/v6/ai")
//@CrossOrigin(origins = "*")
public class AliyunBailianController {
    private final ChatModel chatModel;


    @Resource
    private ChatService chatService;

    public AliyunBailianController(ChatModel chatModel) {
        this.chatModel = chatModel;
    }

    //存储聊天对话
    private Map<String, List<Message>> chatMemoryStore = new ConcurrentHashMap<>();


    @GetMapping("/generate")
    public String generate(@RequestParam(value = "message", defaultValue = "你是谁") String message, @RequestParam(value = "chatId") String chatId) {
        // 根据 chatId 获取对话记录
        List<Message> messages = chatMemoryStore.get(chatId);

        //若不存在，则初始化一份
        if (CollectionUtils.isEmpty(messages)) {
            messages = new ArrayList<>();
            chatMemoryStore.put(chatId, messages);
        }

        // 添加 “用户角色消息” 到聊天记录中
        messages.add(new UserMessage(message));

        // 构建提示词
        Prompt prompt = new Prompt(messages);
        //一次性返回结果
        String responseText = chatModel.call(prompt).getResult().getOutput().getText();

        // 添加 “助手角色消息” 到聊天记录中
        messages.add(new AssistantMessage(responseText));

        return responseText;

    }


    // 1. 🌟 你需要先注入你的业务 Service，比如 ChatMessageService
// @Autowired
// private ChatMessageService chatMessageService;

    @PostMapping(value = "generateStream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<AIResponse> generateSteam(@RequestBody ChatRequest request) {

        String message = request.getMessage();
        String chatId = request.getChatId(); // 🌟 拿到前端传的 chatId

        System.out.println("模型: " + request.getModelName() + ", 联网: " + request.getNetworkSearch());
        System.out.println("当前会话 ID: " + chatId);

        // 系统角色消息
        SystemMessage systemMessage = new SystemMessage("请你扮演小丰java实战专栏的客服人员");
        // 用户角色消息
        UserMessage userMessage = new UserMessage(message);
        // 构造提示词
        Prompt prompt = new Prompt(Arrays.asList(systemMessage, userMessage));

        // 🌟 2. 准备一个 StringBuilder 用来拼接 AI 流式输出的完整内容
        StringBuilder fullResponse = new StringBuilder();

        // 流式输出
        return chatModel.stream(prompt)
                .doOnNext(chatResponse -> {
                    Generation gen = chatResponse.getResult();
                    if (gen != null && gen.getOutput().getText() != null) {
                        String text = gen.getOutput().getText();
                        System.out.println("Chunk: " + text);
                        // 🌟 3. 一边发送，一边拼接完整回复
                        fullResponse.append(text);
                    }
                })
                .mapNotNull(chatResponse -> {
                    Generation generation = chatResponse.getResult();
                    if (generation == null) return null;
                    String text = generation.getOutput().getText();
                    if (text == null || text.trim().isEmpty()) return null;
                    return AIResponse.builder().v(text).build();
                })
                // 🌟 4. 在流结束的时候，保存到数据库
                .doOnComplete(() -> {
                    System.out.println("流式输出结束，开始保存聊天记录...");
                    try {
                        // 保存用户提问
                         chatService.saveMessage(chatId, "user", message);
                        // 保存 AI 回复
                        chatService.saveMessage(chatId, "assistant", fullResponse.toString());

                        System.out.println("聊天记录保存成功！");
                    } catch (Exception e) {
                        System.err.println("保存聊天记录失败: " + e.getMessage());
                        e.printStackTrace();
                    }
                });
    }
}