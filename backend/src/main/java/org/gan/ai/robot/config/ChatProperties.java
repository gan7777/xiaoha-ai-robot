package org.gan.ai.robot.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一模型接入层配置
 * <p>
 * 支持在配置文件中声明多个模型供应商（均走 OpenAI 兼容协议），
 * 通过 xiaoha.chat.provider 指定默认供应商，切换模型只改配置、不动代码。
 */
@Data
@ConfigurationProperties(prefix = "xiaoha.chat")
public class ChatProperties {

    /**
     * 默认供应商标识（对应 providers 中的 key）
     */
    private String provider;

    /**
     * 供应商配置表：key = 供应商标识（如 deepseek / qwen）
     */
    private Map<String, ProviderConfig> providers = new LinkedHashMap<>();

    @Data
    public static class ProviderConfig {
        /**
         * OpenAI 兼容协议端点
         */
        private String baseUrl;
        /**
         * API Key
         */
        private String apiKey;
        /**
         * 模型名称
         */
        private String model;
    }
}
