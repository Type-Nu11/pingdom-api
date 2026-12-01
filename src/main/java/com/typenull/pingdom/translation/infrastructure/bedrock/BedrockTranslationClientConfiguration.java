package com.typenull.pingdom.translation.infrastructure.bedrock;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.InstanceProfileCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;

@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "translation", name = "provider", havingValue = "bedrock", matchIfMissing = true)
public class BedrockTranslationClientConfiguration {

    @Bean(destroyMethod = "close")
    BedrockRuntimeClient translationBedrockRuntimeClient(BedrockTranslationProperties properties) {
        AwsCredentialsProvider credentials = BedrockTranslationProperties.DEFAULT_CHAIN
                .equals(properties.credentialsProvider())
                ? DefaultCredentialsProvider.create()
                : InstanceProfileCredentialsProvider.create();
        // 자격 증명 값은 남기지 않고 호출 대상·자격 증명 출처만 남겨 운영 FAILED 원인을 구분.
        log.info("Bedrock translation client configured enabled={} region={} modelId={} credentialsProvider={}",
                properties.enabled(), properties.region(), properties.modelId(), properties.credentialsProvider());
        return BedrockRuntimeClient.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(credentials)
                .overrideConfiguration(ClientOverrideConfiguration.builder()
                        .apiCallTimeout(properties.apiCallTimeout())
                        .build())
                .build();
    }
}
