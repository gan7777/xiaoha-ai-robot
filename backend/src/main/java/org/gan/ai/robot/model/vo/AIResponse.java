package org.gan.ai.robot.model.vo;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AIResponse {

    //流式响应应答
    private String v;


    // 推理过程
    private String reasoning;

    /**
     * 状态事件（非答案内容），如 searching = 正在联网检索中。
     *
     * 作用：让 SSE 连接在耗时操作（联网搜索 + 抓取网页正文）期间保持有数据流动，
     * 避免长时间零字节导致连接被浏览器/代理/操作系统掐断。
     * 注意：该事件在 Advisor 链之外构造，因此不会被落库 Advisor 累积进答案正文。
     */
    private String status;


}
