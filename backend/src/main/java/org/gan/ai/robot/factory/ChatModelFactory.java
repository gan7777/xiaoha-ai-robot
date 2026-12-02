package org.gan.ai.robot.factory;

import lombok.extern.slf4j.Slf4j;
import org.gan.ai.robot.config.ChatProperties;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 统一模型接入层（工厂模式）
 * <p>
 * 背景：此前模型构造散落在两处 —— ChatClientConfig 注入自动装配的 OpenAiChatModel、
 * AiCustomerServiceController 手动 OpenAiChatModel.builder()。本工厂按
 * xiaoha.chat.providers 配置统一构建并缓存各供应商的 ChatModel：
 * <ul>
 *     <li>所有供应商均走 OpenAI 兼容协议（DashScope compatible-mode 等）</li>
 *     <li>新增/切换模型只改配置（xiaoha.chat.provider），不动业务代码，满足开闭原则</li>
 *     <li>未声明 provider 配置时，回退到 Spring AI 自动装配的模型（spring.ai.openai.*），向后兼容</li>
 * </ul>
 */
@Slf4j
@Component
public class ChatModelFactory {

    private final ChatProperties props;
    private final OpenAiChatModel autoConfiguredModel;
    private final Map<String, ChatModel> cache = new ConcurrentHashMap<>();

    public ChatModelFactory(ChatProperties props,
                            ObjectProvider<OpenAiChatModel> autoConfiguredModel) {
        this.props = props;
        this.autoConfiguredModel = autoConfiguredModel.getIfAvailable();
    }

    /**
     * 获取默认供应商的 ChatModel
     */
    public ChatModel getDefault() {
        return get(props.getProvider());
    }

    /**
     * 按供应商标识获取 ChatModel（带缓存，同一供应商只构建一次）
     *
     * @param providerName 供应商标识，为空时取默认供应商
     */
    public ChatModel get(String providerName) {
        String name = (providerName == null || providerName.isBlank())
                ? props.getProvider() : providerName;
        if (name == null || name.isBlank()) {
            name = "default";
        }
        return cache.computeIfAbsent(name, this::build);
    }

    private ChatModel build(String name) {
        ChatProperties.ProviderConfig cfg = props.getProviders().get(name);

        // 未配置该供应商：回退到 Spring AI 自动装配模型（spring.ai.openai.*），保持向后兼容
        if (cfg == null || isBlank(cfg.getBaseUrl())) {
            if (autoConfiguredModel != null) {
                log.warn("## 未找到供应商配置 xiaoha.chat.providers.{}，回退到 spring.ai.openai 自动装配的模型", name);
                return autoConfiguredModel;
            }
            throw new IllegalArgumentException(
                    "未找到模型供应商配置: xiaoha.chat.providers." + name + "，且无 spring.ai.openai 自动装配模型可用");
        }

        log.info("## 统一模型接入层: 构建供应商 [{}] 模型 [{}]", name, cfg.getModel());
        return OpenAiChatModel.builder()
                .options(OpenAiChatOptions.builder()
                        .baseUrl(cfg.getBaseUrl())
                        .apiKey(cfg.getApiKey())
                        .model(cfg.getModel())
                        .build())
                .build();
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
