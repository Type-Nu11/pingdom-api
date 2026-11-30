package com.typenull.pingdom.translation.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 일괄 번역 요청의 응답 대기·공급자 동시 호출·claim lease 정책.
 *
 * @param requestTimeout 한 요청이 공급자 결과를 기다리는 최대 시간. 초과 항목은 FAILED로 응답하고 백그라운드 결과는 저장
 * @param claimLease 공급자 호출 claim 유지 시간. 공급자 connect+read timeout보다 길어야 함
 * @param pollInterval 다른 요청이 번역 중인 항목의 저장 결과 확인 간격
 * @param maxConcurrency 서버 인스턴스 전체의 공급자 동시 호출 수
 * @param queueCapacity 대기 가능한 공급자 호출 수. 초과 항목은 즉시 FAILED
 */
@ConfigurationProperties(prefix = "translation")
public record TranslationProperties(
        Duration requestTimeout,
        Duration claimLease,
        Duration pollInterval,
        Integer maxConcurrency,
        Integer queueCapacity
) {

    public TranslationProperties {
        requestTimeout = positiveOr(requestTimeout, Duration.ofSeconds(12));
        claimLease = positiveOr(claimLease, Duration.ofSeconds(30));
        pollInterval = positiveOr(pollInterval, Duration.ofMillis(200));
        maxConcurrency = maxConcurrency == null || maxConcurrency < 1 ? 8 : maxConcurrency;
        queueCapacity = queueCapacity == null || queueCapacity < 0 ? 200 : queueCapacity;
    }

    private static Duration positiveOr(Duration value, Duration fallback) {
        return value == null || !value.isPositive() ? fallback : value;
    }
}
