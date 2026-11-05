package org.gan.ai.robot;


import jakarta.annotation.Resource;
import org.gan.ai.robot.domain.dos.ChatDO;
import org.gan.ai.robot.domain.mapper.ChatMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.UUID;

@SpringBootTest
@ActiveProfiles("dev")
public class MybatisPlusTests {

    @Resource
    private ChatMapper chatMapper;

    @Test
    void textInsert(){
        chatMapper.insert(ChatDO.builder()
                .uuid(UUID.randomUUID().toString())
                .summary("新对话")
                .createTime(LocalDateTime.now())
                .updateTime(LocalDateTime.now())
                .build());
    }
}
