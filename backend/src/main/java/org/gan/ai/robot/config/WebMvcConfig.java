package org.gan.ai.robot.config;

import org.gan.ai.robot.interceptor.AuthTokenInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置：注册业务接口 Token 鉴权拦截器
 *
 * 拦截范围：/chat/** 与 /customer-service/**（通用对话 + 知识库客服全部接口）
 * 鉴权开关：xiaoha.auth.token（可用环境变量 XIAOHA_AUTH_TOKEN 注入），为空时关闭鉴权
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${xiaoha.auth.token:}")
    private String authToken;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AuthTokenInterceptor(authToken))
                .addPathPatterns("/chat/**", "/customer-service/**");
    }
}
