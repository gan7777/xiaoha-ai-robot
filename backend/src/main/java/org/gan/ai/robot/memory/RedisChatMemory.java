package org.gan.ai.robot.memory;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.gan.ai.robot.domain.dos.ChatMessageDO;
import org.gan.ai.robot.domain.mapper.ChatMessageMapper;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Redis 分布式会话记忆
 * <p>
 * 实现标准 {@link ChatMemory} 接口，把会话窗口从单机内存/直查 DB 升级为 Redis 存储：
 * <ul>
 *     <li>按 conversationId（chatId）隔离，天然支持多用户/多实例部署</li>
 *     <li>Redis List 存储最近 N 条消息（LTRIM 滑动窗口），并设置 TTL 自动过期，防止冷会话占用内存</li>
 *     <li>读穿透：Redis 未命中时从 PostgreSQL（消息落库的真实来源）回填最近 N 条，重启/过期后上下文不丢</li>
 * </ul>
 * 消息体序列化为 {"role":"user|assistant","content":"..."} 的 JSON。
 */
@Slf4j
public class RedisChatMemory implements ChatMemory {

    private static final String KEY_PREFIX = "xiaoha:chat:memory:";

    private final StringRedisTemplate redisTemplate;
    private final ChatMessageMapper chatMessageMapper;
    private final ObjectMapper objectMapper;
    private final int maxMessages;
    private final Duration ttl;

    public RedisChatMemory(StringRedisTemplate redisTemplate,
                           ChatMessageMapper chatMessageMapper,
                           ObjectMapper objectMapper,
                           int maxMessages,
                           Duration ttl) {
        this.redisTemplate = redisTemplate;
        this.chatMessageMapper = chatMessageMapper;
        this.objectMapper = objectMapper;
        this.maxMessages = maxMessages;
        this.ttl = ttl;
    }

    @Override
    public void add(String conversationId, List<Message> messages) {
        if (conversationId == null || messages == null || messages.isEmpty()) {
            return;
        }
        String key = key(conversationId);
        for (Message message : messages) {
            // 只保留用户与助手消息（SystemMessage 等每轮由提示词动态拼装，不进会话窗口）
            String type = message.getMessageType().getValue();
            if (!Objects.equals(type, MessageType.USER.getValue())
                    && !Objects.equals(type, MessageType.ASSISTANT.getValue())) {
                continue;
            }
            redisTemplate.opsForList().rightPush(key, serialize(type, message.getText()));
        }
        // 滑动窗口：仅保留最近 maxMessages 条
        redisTemplate.opsForList().trim(key, -maxMessages, -1);
        redisTemplate.expire(key, ttl);
    }

    @Override
    public List<Message> get(String conversationId) {
        String key = key(conversationId);
        List<String> raw = redisTemplate.opsForList().range(key, 0, -1);

        // 读穿透：Redis 未命中（首次对话/过期/重启）时，从 PostgreSQL 回填最近窗口
        if (raw == null || raw.isEmpty()) {
            List<Message> backfilled = loadFromDatabase(conversationId);
            if (!backfilled.isEmpty()) {
                log.info("## Redis 会话记忆未命中 [{}]，从数据库回填 {} 条", conversationId, backfilled.size());
                add(conversationId, backfilled);
            }
            return backfilled;
        }

        List<Message> messages = new ArrayList<>();
        for (String json : raw) {
            Message message = deserialize(json);
            if (message != null) {
                messages.add(message);
            }
        }
        return messages;
    }

    @Override
    public void clear(String conversationId) {
        redisTemplate.delete(key(conversationId));
    }

    /**
     * 从数据库回填最近窗口（与 CustomChatMemoryAdvisor 相同的查询口径：按创建时间倒序取 N 条再升序还原）
     */
    private List<Message> loadFromDatabase(String chatUuid) {
        List<ChatMessageDO> dos = chatMessageMapper.selectList(Wrappers.<ChatMessageDO>lambdaQuery()
                .eq(ChatMessageDO::getChatUuid, chatUuid)
                .orderByDesc(ChatMessageDO::getCreateTime)
                .last(String.format("LIMIT %d", maxMessages)));

        List<Message> messages = new ArrayList<>();
        dos.stream()
                .sorted(Comparator.comparing(ChatMessageDO::getCreateTime))
                .forEach(doItem -> {
                    if (Objects.equals(doItem.getRole(), MessageType.USER.getValue())) {
                        messages.add(new UserMessage(doItem.getContent()));
                    } else if (Objects.equals(doItem.getRole(), MessageType.ASSISTANT.getValue())) {
                        messages.add(new AssistantMessage(doItem.getContent()));
                    }
                });
        return messages;
    }

    private String serialize(String role, String content) {
        try {
            return objectMapper.writeValueAsString(new MemoryMessage(role, content));
        } catch (Exception e) {
            throw new IllegalStateException("会话记忆序列化失败", e);
        }
    }

    private Message deserialize(String json) {
        try {
            MemoryMessage memoryMessage = objectMapper.readValue(json, MemoryMessage.class);
            if (Objects.equals(memoryMessage.role(), MessageType.USER.getValue())) {
                return new UserMessage(memoryMessage.content());
            }
            if (Objects.equals(memoryMessage.role(), MessageType.ASSISTANT.getValue())) {
                return new AssistantMessage(memoryMessage.content());
            }
            return null;
        } catch (Exception e) {
            log.warn("## 会话记忆反序列化失败，跳过该条: {}", json);
            return null;
        }
    }

    private String key(String conversationId) {
        return KEY_PREFIX + conversationId;
    }

    /**
     * 记忆消息体（role + content）
     */
    record MemoryMessage(String role, String content) {
    }
}
