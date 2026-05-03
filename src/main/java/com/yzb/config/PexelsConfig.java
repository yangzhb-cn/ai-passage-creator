package com.yzb.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * @author yangzhibin
 * @date 2026/5/4 03:22
 * @description Pexels 配置。
 */
@Data
@Configuration
// 把配置文件里 pexels 开头的配置，自动绑定到这个 Java 类的字段上。
@ConfigurationProperties(prefix = "pexels")
public class PexelsConfig {

    /**
     * Pexels API Key。
     */
    private String apiKey;
}
