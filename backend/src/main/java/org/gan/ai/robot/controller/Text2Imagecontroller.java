package org.gan.ai.robot.controller;


import com.alibaba.dashscope.aigc.imagegeneration.*;
import com.alibaba.dashscope.exception.ApiException;
import com.alibaba.dashscope.exception.NoApiKeyException;
import com.alibaba.dashscope.exception.UploadFileException;
import com.alibaba.dashscope.utils.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.awt.*;
import java.util.Collections;

@RestController
@RequestMapping("/v10/ai")
@Slf4j
public class Text2Imagecontroller {

       @Value("${dashscope.api-key}")
       private String apiKey;


       @GetMapping("text2img")
       public String text2Image(@RequestParam(value = "prompt") String prompt){
           // 构建用户消息
           //    - role: 消息角色，固定为 "user"
           //    - content: 内容数组，每个元素为一个 map，这里通过 {"text": prompt} 传入正向提示词
           ImageGenerationMessage message= ImageGenerationMessage.builder()
                   .role("user")
                   .content(Collections.singletonList(
                           Collections.singletonMap("text",prompt)
                   )).build();
           // 构建文生图请求参数
           ImageGenerationParam param=ImageGenerationParam.builder()
                   .apiKey(apiKey)
                   .model("wan2.6-t2i")
                   .n(1)
                   .size("1280*1280")
                   .negativePrompt("")
                   .promptExtend(true)
                   .watermark(false)
                   .messages(Collections.singletonList(message))
                   .build();

           // 同步调用大模型，直到模型生成完成
           ImageGeneration imageGeneration=new ImageGeneration();
           ImageGenerationResult result=null;
           try{
               log.info("## 同步调用，请稍等一会");
               result=imageGeneration.call(param);
           }catch (ApiException| NoApiKeyException| UploadFileException e){
               log.error("",e);
           }
           return JsonUtils.toJson(result);
       }
}
