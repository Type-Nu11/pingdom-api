package com.typenull.pingdom.translation.infrastructure.qwen;

import com.typenull.pingdom.shared.config.proxy.OiletProxyProperties;
import com.typenull.pingdom.translation.application.TranslationProperties;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class QwenTranslationClientConfiguration {

    @Bean
    RestClient qwenTranslationRestClient(QwenTranslationProperties properties, OiletProxyProperties oiletProxy) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());
        oiletProxy.applyTo(requestFactory);

        return RestClient.builder()
                .baseUrl(oiletProxy.targetUrl(properties.baseUrl()))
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
