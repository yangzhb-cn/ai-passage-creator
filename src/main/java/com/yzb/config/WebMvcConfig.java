package com.yzb.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * @author yangzhibin
 * @date 2026/5/4
 * @description Web MVC 配置。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private static final long ASYNC_TIMEOUT_MS = 10 * 60 * 1000L;

    /**
     * 放宽 StreamingResponseBody 这类异步响应的超时时间。
     */
    @Override
    public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
        configurer.setDefaultTimeout(ASYNC_TIMEOUT_MS);
    }
}
