package org.gan.ai.robot.config;


import org.gan.ai.robot.factory.ChatModelFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(ChatProperties.class)
public class ChatClientConfig {
       /**
        * 统一模型接入层：ChatClient 统一由 ChatModelFactory 的默认供应商构建，
        * 切换模型只改配置 xiaoha.chat.provider（未配置时回退 spring.ai.openai 自动装配模型）
        */
       @Bean
       public ChatClient chatClient(ChatModelFactory chatModelFactory){
           return ChatClient.builder(chatModelFactory.getDefault())
                   .build();
       }
}
