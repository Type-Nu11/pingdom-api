package com.typenull.pingdom.translation.infrastructure.anthropic;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "translation", name = "provider", havingValue = "anthropic", matchIfMissing = true)
public class AnthropicTranslationClientConfiguration {

    @Bean(destroyMethod = "close")
    AnthropicClient translationAnthropicClient(AnthropicTranslationProperties properties) {
        // 키 값은 남기지 않고 설정 존재 여부와 모델만 남겨 운영 FAILED 원인을 구분.
        log.info("Anthropic translation client configured enabled={} apiKeyPresent={} model={}",
                properties.enabled(), properties.apiKey() != null, properties.model());
        if (properties.enabled() && properties.apiKey() == null) {
            log.warn("Anthropic translation provider unavailable reason=api_key_missing; "
                    + "all uncached translations will return FAILED until ANTHROPIC_API_KEY is injected");
        }
        // 키가 없어도 bean은 만들고, 호출 전 isAvailable()로 막는다. SDK가 빈 키를 거부하지 않도록 placeholder 사용.
        return AnthropicOkHttpClient.builder()
                .apiKey(properties.apiKey() == null ? "missing" : properties.apiKey())
                .baseUrl(properties.baseUrl())
                .timeout(properties.timeout())
                .maxRetries(properties.maxRetries())
                .build();
    }
}
