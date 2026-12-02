package com.typenull.pingdom.translation.infrastructure.gemini;

import java.net.URI;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "translation", name = "provider", havingValue = "gemini")
public class GeminiTranslationClientConfiguration {

    /** release에는 Oilet 프록시가 없어(#1830 revert) Gemini API에 직접 연결. */
    @Bean
    RestClient geminiTranslationRestClient(GeminiTranslationProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());
        // 키 값은 남기지 않고 설정 존재 여부와 호출 대상만 남겨 운영 FAILED 원인을 구분.
        log.info("Gemini translation client configured enabled={} apiKeyPresent={} model={} providerHost={}",
                properties.enabled(), properties.apiKey() != null, properties.model(),
                URI.create(properties.baseUrl()).getHost());
        if (properties.enabled() && properties.apiKey() == null) {
            log.warn("Gemini translation provider unavailable reason=api_key_missing; "
                    + "all uncached translations will return FAILED until GEMINI_API_KEY is injected");
        }
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
