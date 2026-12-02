package org.gan.ai.robot.config;

import org.gan.ai.robot.tools.XiaohaMcpTools;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MCP Server 配置
 * <p>
 * 引入 spring-ai-starter-mcp-server-webmvc 后，本应用即成为标准 MCP 服务端：
 * 把联网搜索（SearXNG）与私有知识库检索（PGVector）注册为 MCP 工具，
 * 任意 MCP 客户端可经 SSE 端点发现并调用。
 */
@Configuration
public class McpServerConfig {

    @Bean
    public ToolCallbackProvider xiaohaToolCallbackProvider(XiaohaMcpTools xiaohaMcpTools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(xiaohaMcpTools)
                .build();
    }
}
