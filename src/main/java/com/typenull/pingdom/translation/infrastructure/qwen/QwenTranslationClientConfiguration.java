package com.typenull.pingdom.translation.infrastructure.qwen;

import com.typenull.pingdom.translation.application.TranslationProperties;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.net.URI;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Slf4j
@Configuration
public class QwenTranslationClientConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "translation", name = "provider", havingValue = "qwen")
    RestClient qwenTranslationRestClient(QwenTranslationProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());
        // 키 값은 남기지 않고 설정 존재 여부와 호출 대상만 남겨 운영 FAILED 원인을 구분.
        log.info("Qwen translation client configured enabled={} apiKeyPresent={} providerHost={}",
                properties.enabled(), properties.apiKey() != null, URI.create(properties.baseUrl()).getHost());
        if (properties.enabled() && properties.apiKey() == null) {
            // 배포는 readiness만 보고 성공하므로, 키 누락으로 모든 번역이 FAILED가 되는 상태를 기동 시 경고로 드러낸다.
            log.warn("Qwen translation provider unavailable reason=api_key_missing; "
                    + "all uncached translations will return FAILED until DASHSCOPE_API_KEY is injected");
        }

        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    /** 공급자 동시 호출 수와 대기열을 제한해 피드 스크롤 폭주가 외부 과금·스레드를 고갈시키지 않게 함. */
    @Bean(name = "translationExecutor", destroyMethod = "shutdown")
    ExecutorService translationExecutor(TranslationProperties properties) {
        AtomicInteger sequence = new AtomicInteger();
        return new ThreadPoolExecutor(
                properties.maxConcurrency(),
                properties.maxConcurrency(),
                60, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(Math.max(1, properties.queueCapacity())),
                runnable -> {
                    Thread thread = new Thread(runnable, "content-translation-" + sequence.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy()
        );
    }
}
