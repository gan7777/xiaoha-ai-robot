package org.gan.ai.robot.config;



import org.gan.ai.robot.utils.JsonUtil;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class JsonUtilInitializer {

    public JsonUtilInitializer(ObjectMapper objectMapper){
        JsonUtil.init(objectMapper);
    }
}
