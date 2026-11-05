package org.gan.ai.robot.model.vo.dto;


import lombok.Data;

@Data
public class ChatRequest {

    private String message;
    private String chatId;
    private String modelName;
    private Boolean networkSearch;
}
