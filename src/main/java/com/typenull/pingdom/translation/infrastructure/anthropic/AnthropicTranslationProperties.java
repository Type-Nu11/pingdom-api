package com.typenull.pingdom.translation.infrastructure.anthropic;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Anthropic Claude 번역 설정 (#1945, 기본 공급자). API 키는 서버 시크릿 ANTHROPIC_API_KEY로만 주입.
 */
@ConfigurationProperties(prefix = "translation.anthropic")
public record AnthropicTranslationProperties(
        Boolean enabled,
        String apiKey,
        String model,
        String baseUrl,
        Duration timeout,
        Integer maxRetries,
        Long maxTokens
) {

    public AnthropicTranslationProperties {
        enabled = Boolean.TRUE.equals(enabled);
        apiKey = normalize(apiKey);
        model = normalize(model) == null ? "claude-haiku-5-5" : normalize(model);
        baseUrl = normalize(baseUrl) == null ? "https://api.anthropic.com" : normalize(baseUrl);
        timeout = timeout == null || !timeout.isPositive() ? Duration.ofSeconds(10) : timeout;
        maxRetries = maxRetries == null || maxRetries < 0 ? 1 : maxRetries;
        maxTokens = maxTokens == null || maxTokens < 1 ? 4096L : maxTokens;
    }

    public boolean usable() {
        return enabled && apiKey != null;
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
