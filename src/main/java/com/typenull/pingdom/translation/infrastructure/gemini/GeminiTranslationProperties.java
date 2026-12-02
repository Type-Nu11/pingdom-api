package com.typenull.pingdom.translation.infrastructure.gemini;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Gemini 번역 호출 설정. 첫 상담 안내와 같은 서버 시크릿 GEMINI_API_KEY를 사용하되, 활성 여부·모델·timeout은
 * 번역 전용 값으로 분리해 상담 기능 설정 변경이 번역에 영향을 주지 않게 함.
 */
@ConfigurationProperties(prefix = "translation.gemini")
public record GeminiTranslationProperties(
        Boolean enabled,
        String apiKey,
        String model,
        String baseUrl,
        Duration connectTimeout,
        Duration readTimeout,
        Integer maxOutputTokens
) {

    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
    private static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";

    public GeminiTranslationProperties {
        enabled = Boolean.TRUE.equals(enabled);
        apiKey = normalize(apiKey);
        model = normalize(model) == null ? DEFAULT_MODEL : normalize(model);
        baseUrl = normalize(baseUrl) == null ? DEFAULT_BASE_URL : normalize(baseUrl);
        connectTimeout = connectTimeout == null || !connectTimeout.isPositive() ? Duration.ofSeconds(2) : connectTimeout;
        readTimeout = readTimeout == null || !readTimeout.isPositive() ? Duration.ofSeconds(10) : readTimeout;
        maxOutputTokens = maxOutputTokens == null || maxOutputTokens < 1 ? 4096 : maxOutputTokens;
    }

    public boolean usable() {
        return enabled && apiKey != null;
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
