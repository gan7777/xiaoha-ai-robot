package org.gan.ai.robot.advisor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import reactor.core.publisher.Flux;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 安全护栏 Advisor（Guardrail）
 *
 * 职责：在请求进入模型之前做前置拦截——命中拦截词库（Prompt 注入特征 / 业务敏感词）
 * 时直接返回拒绝文案，不再调用大模型，节省无效调用的 token 成本。
 *
 * 设计要点：
 * - order = 0，保证在 RAG 检索 / 联网搜索 / 记忆注入 / 落库日志（order 1~99）之前执行
 * - 词库外置在 classpath:guardrail/blocklist.txt，一行一条，# 开头为注释，可随时增删
 * - 匹配方式：用户输入小写化后 contains 判断（简单可靠，demo 场景够用）
 * - 词库加载失败时护栏降级为放行（fail-open），不阻塞正常对话
 * - 拒绝文案会继续走后续 Advisor 链（含落库 Advisor），因此拦截记录同样会入库留痕
 */
@Slf4j
public class GuardrailAdvisor implements StreamAdvisor {

    /**
     * 命中拦截词库时返回给用户的统一拒绝文案
     */
    public static final String REFUSAL_TEXT =
            "抱歉，你的请求包含不支持的内容，已被安全护栏拦截。请调整提问内容后重试。";

    /**
     * 拦截词库（启动时从 classpath 加载一次）
     */
    private static final Set<String> BLOCKLIST = loadBlocklist();

    private static Set<String> loadBlocklist() {
        Set<String> words = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                GuardrailAdvisor.class.getClassLoader().getResourceAsStream("guardrail/blocklist.txt"),
                StandardCharsets.UTF_8))) {
            if (reader != null) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String word = line.trim();
                    if (!word.isEmpty() && !word.startsWith("#")) {
                        words.add(word);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Guardrail 词库加载失败，护栏降级为放行: {}", e.getMessage());
        }
        return Collections.unmodifiableSet(words);
    }

    @Override
    public String getName() {
        return getClass().getSimpleName();
    }

    @Override
    public int getOrder() {
        // 最高优先级：先于所有业务 Advisor 执行
        return 0;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {
        String userMessage = chatClientRequest.prompt().getUserMessage() == null
                ? ""
                : chatClientRequest.prompt().getUserMessage().getText();

        if (isBlocked(userMessage)) {
            log.warn("Guardrail 拦截命中, 请求不进入大模型. 输入: {}", userMessage);

            // 直接构造拒绝响应短路返回，不调用 chain.nextStream()（即不调用 LLM）
            ChatResponse refusal = ChatResponse.builder()
                    .generations(List.of(new Generation(new AssistantMessage(REFUSAL_TEXT))))
                    .build();

            return Flux.just(ChatClientResponse.builder()
                    .chatResponse(refusal)
                    .context(new HashMap<>(chatClientRequest.context()))
                    .build());
        }

        // 未命中：放行，交给后续 Advisor 链（RAG / 记忆 / 落库 ...）
        return streamAdvisorChain.nextStream(chatClientRequest);
    }

    /**
     * 拦截判定：输入包含任意拦截词（大小写不敏感）
     */
    private boolean isBlocked(String text) {
        if (text == null || text.isBlank() || BLOCKLIST.isEmpty()) {
            return false;
        }
        String lower = text.toLowerCase();
        return BLOCKLIST.stream().anyMatch(lower::contains);
    }
}
