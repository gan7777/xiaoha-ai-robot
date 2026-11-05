package org.gan.ai.robot.domain.dos;


import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@Builder
@NoArgsConstructor
@TableName("t_chat_message")
public class ChatMessageDO {

         @TableId(type = IdType.AUTO)
         private Long id;
         private String chatUuid;
         private String content;
         private String role;
         private LocalDateTime createTime;
         private String reasoningContent;

         /**
          * 生成状态：1=流式正常完成；0=中断/异常（内容可能不完整）
          */
         private Integer status;

}
