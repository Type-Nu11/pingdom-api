package com.typenull.pingdom.translation.infrastructure.qwen;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Alibaba Cloud Model Studio 싱가포르 리전 Qwen-MT 호출 설정. API 키는 서버 시크릿 DASHSCOPE_API_KEY로만 주입.
 */
@ConfigurationProperties(prefix = "translation.qwen")
public record QwenTranslationProperties(
        Boolean enabled,
        String apiKey,
        String model,
        String baseUrl,
        Duration connectTimeout,
        Duration readTimeout
) {

    private static final String DEFAULT_BASE_URL = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1";
    private static final String DEFAULT_MODEL = "qwen-mt-flash";

    public QwenTranslationProperties {
        enabled = Boolean.TRUE.equals(enabled);
        apiKey = normalize(apiKey);
        model = normalize(model) == null ? DEFAULT_MODEL : normalize(model);
        baseUrl = normalize(baseUrl) == null ? DEFAULT_BASE_URL : normalize(baseUrl);
        connectTimeout = connectTimeout == null || !connectTimeout.isPositive() ? Duration.ofSeconds(2) : connectTimeout;
        readTimeout = readTimeout == null || !readTimeout.isPositive() ? Duration.ofSeconds(10) : readTimeout;
    }

    public boolean usable() {
        return enabled && apiKey != null;
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
