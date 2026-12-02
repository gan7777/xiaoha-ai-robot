package org.gan.ai.robot.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.gan.ai.robot.domain.mapper.ChatMessageMapper;
import org.gan.ai.robot.memory.RedisChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

/**
 * Redis 分布式会话记忆装配
 * <p>
 * 通过 xiaoha.chat.memory=redis 开启（默认 memory，即原有 DB 直查口径，行为不变）。
 * 开启后对话记忆写入 Redis（多用户隔离 + TTL 过期），数据库仍是落库事实来源，
 * Redis 未命中时读穿透回填。
 */
@Configuration
@ConditionalOnProperty(name = "xiaoha.chat.memory", havingValue = "redis")
public class RedisChatMemoryConfig {

    @Bean
    public RedisChatMemory redisChatMemory(StringRedisTemplate stringRedisTemplate,
                                           ChatMessageMapper chatMessageMapper,
                                           ObjectMapper objectMapper,
                                           @Value("${xiaoha.chat.redis.max-messages:10}") int maxMessages,
                                           @Value("${xiaoha.chat.redis.ttl-hours:24}") int ttlHours) {
        return new RedisChatMemory(stringRedisTemplate, chatMessageMapper, objectMapper,
                maxMessages, Duration.ofHours(ttlHours));
    }
}
