package org.gan.ai.robot.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 对话/知识库接口 Token 鉴权拦截器
 *
 * 设计说明：
 * - 鉴权开关由配置 xiaoha.auth.token 控制（支持环境变量 XIAOHA_AUTH_TOKEN 覆盖）
 * - 配置为空 = 鉴权关闭，放行所有请求（本地开发模式，行为与未引入鉴权时完全一致）
 * - 配置非空 = 强制校验请求头 X-Auth-Token，缺失或不匹配返回 401
 *
 * 覆盖范围（见 WebMvcConfig）：/chat/** 与 /customer-service/**
 * 即通用对话、知识库客服的全部接口（含 SSE 流式、文件上传、分片合并）。
 */
@Slf4j
public class AuthTokenInterceptor implements HandlerInterceptor {

    /**
     * 前端携带凭证的请求头名称（fetch-event-source headers 中配置）
     */
    public static final String HEADER_NAME = "X-Auth-Token";

    private final String token;

    public AuthTokenInterceptor(String token) {
        this.token = token;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 未配置 token：鉴权关闭，直接放行（保持本地开发向后兼容）
        if (token == null || token.isBlank()) {
            return true;
        }

        String provided = request.getHeader(HEADER_NAME);
        if (token.equals(provided)) {
            return true;
        }

        log.warn("鉴权失败: uri={}, remote={}, 原因={}",
                request.getRequestURI(), request.getRemoteAddr(),
                provided == null ? "缺少请求头" : "token 不匹配");

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(
                "{\"success\":false,\"errorCode\":\"AUTH_401\",\"message\":\"无效的访问凭证\"}");
        return false;
    }
}
