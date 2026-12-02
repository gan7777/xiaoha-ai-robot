package org.gan.ai.robot.tools;

import lombok.extern.slf4j.Slf4j;
import org.gan.ai.robot.model.vo.dto.SearchResultDTO;
import org.gan.ai.robot.service.SearXNGService;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 对外暴露的 MCP 工具集（MCP Server 侧）
 * <p>
 * 由 spring-ai-starter-mcp-server-webmvc 自动装配为标准 MCP 服务，
 * 任意 MCP 客户端（Claude Desktop / Cursor / 其他 Agent）均可通过
 * SSE 端点（默认 /sse）发现并调用这些工具。
 */
@Slf4j
@Service
public class XiaohaMcpTools {

    private final SearXNGService searXNGService;
    private final VectorStore vectorStore;

    public XiaohaMcpTools(SearXNGService searXNGService, VectorStore vectorStore) {
        this.searXNGService = searXNGService;
        this.vectorStore = vectorStore;
    }

    /**
     * 联网搜索工具
     */
    @Tool(description = "联网搜索：根据关键词搜索互联网，返回结果列表（链接 + 正文摘要）")
    public String webSearch(
            @ToolParam(description = "搜索关键词") String query) {
        log.info("## [MCP] 联网搜索工具被调用: {}", query);

        List<SearchResultDTO> results = searXNGService.search(query);
        if (results == null || results.isEmpty()) {
            return "未搜索到相关内容";
        }

        StringBuilder sb = new StringBuilder();
        int index = 1;
        for (SearchResultDTO result : results) {
            sb.append("[").append(index++).append("] ").append(result.getUrl()).append("\n")
              .append(result.getContent()).append("\n\n");
        }
        return sb.toString();
    }

    /**
     * 私有知识库检索工具
     */
    @Tool(description = "知识库检索：从「小哈 AI 助手」的私有知识库（PGVector 向量库）中检索与问题相关的文档片段")
    public String knowledgeRetrieve(
            @ToolParam(description = "检索问题") String query) {
        log.info("## [MCP] 知识库检索工具被调用: {}", query);

        List<Document> documents = vectorStore.similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(3)
                .build());

        if (documents == null || documents.isEmpty()) {
            return "知识库中未检索到相关内容";
        }

        StringBuilder sb = new StringBuilder();
        int index = 1;
        for (Document document : documents) {
            sb.append("[").append(index++).append("] ").append(document.getText()).append("\n\n");
        }
        return sb.toString();
    }
}
