package org.gan.ai.robot.controller;

import com.alibaba.dashscope.aigc.videosynthesis.VideoSynthesis;
import com.alibaba.dashscope.aigc.videosynthesis.VideoSynthesisParam;
import com.alibaba.dashscope.aigc.videosynthesis.VideoSynthesisResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/v12/ai")
@Slf4j
public class Text2VideoController {

    @Value("${dashscope.api-key}")
    private String apiKey;

    @GetMapping("/text2video")
    public String text2video(@RequestParam(value = "prompt") String prompt) {
        try {
            // 1. 设置视频处理参数
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("prompt_extend", true); // 开启 prompt 智能改写

            // 2. 读取本地图片
            ClassPathResource imageResource = new ClassPathResource("/images/OIP-C.webp");
            String imgUrl = "file:///" + imageResource.getFile().getAbsolutePath().replace("\\", "/");

            // 3. 构建请求参数
            VideoSynthesisParam param = VideoSynthesisParam.builder()
                    .apiKey(apiKey)
                    .model("wanx2.1-i2v-plus")
                    .prompt(prompt)
                    .imgUrl(imgUrl)
                    .parameters(parameters)
                    .build();

            log.info("正在生成视频，请稍等...");
            VideoSynthesis vs = new VideoSynthesis();
            VideoSynthesisResult result = vs.call(param);

            // 4. 直接从结果中获取完整视频 URL（已包含签名参数）
            String fullVideoUrl = result.getOutput().getVideoUrl();

            // 5. 返回简洁结果
            return String.format(
                    "{\"task_id\":\"%s\",\"task_status\":\"%s\",\"video_url\":\"%s\"}",
                    result.getOutput().getTaskId(),
                    result.getOutput().getTaskStatus(),
                    fullVideoUrl
            );

        } catch (IOException e) {
            log.error("读取图片失败", e);
            return "{\"error\":\"图片读取失败，请检查 src/main/resources/images/OIP-C.webp 是否存在\"}";
        } catch (Exception e) {
            log.error("视频生成失败", e);
            return "{\"error\":\"" + e.getMessage() + "\"}";
        }
    }
}