package com.typenull.pingdom.translation.infrastructure.bedrock;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Amazon Bedrock Converse 번역 설정 (#1945).
 *
 * @param credentialsProvider {@code instance-profile}이면 EC2 인스턴스 역할만 사용(운영 기본). 운영 env의
 *                            S3용 access key가 기본 provider chain에서 먼저 선택되는 것을 피하기 위함.
 *                            {@code default}면 AWS 기본 provider chain(로컬 개발 등)
 */
@ConfigurationProperties(prefix = "translation.bedrock")
public record BedrockTranslationProperties(
        Boolean enabled,
        String region,
        String modelId,
        String credentialsProvider,
        Duration apiCallTimeout,
        Integer maxTokens
) {

    public static final String INSTANCE_PROFILE = "instance-profile";
    public static final String DEFAULT_CHAIN = "default";

    public BedrockTranslationProperties {
        enabled = Boolean.TRUE.equals(enabled);
        region = normalize(region) == null ? "us-east-1" : normalize(region);
        modelId = normalize(modelId) == null ? "amazon.nova-micro-v1:0" : normalize(modelId);
        credentialsProvider = DEFAULT_CHAIN.equalsIgnoreCase(normalize(credentialsProvider))
                ? DEFAULT_CHAIN : INSTANCE_PROFILE;
        apiCallTimeout = apiCallTimeout == null || !apiCallTimeout.isPositive() ? Duration.ofSeconds(10) : apiCallTimeout;
        maxTokens = maxTokens == null || maxTokens < 1 ? 4096 : maxTokens;
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
