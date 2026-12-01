package com.typenull.pingdom.translation.infrastructure.qwen;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typenull.pingdom.translation.application.TranslationProvider;
import com.typenull.pingdom.translation.domain.TranslationLanguage;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * DashScope OpenAI 호환 Chat Completions로 Qwen-MT를 호출하는 번역 어댑터.
 * 원문은 번역 대상 데이터로만 전달하며, 원문·번역문·API 키는 로그에 남기지 않음.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QwenMtTranslationClient implements TranslationProvider {

    private static final ObjectMapper ERROR_READER = new ObjectMapper();
    /** 공급자 오류 코드만 남기고, 본문·메시지처럼 원문이 섞일 수 있는 값은 로그에 넣지 않음. */
    private static final Pattern SAFE_ERROR_CODE = Pattern.compile("[A-Za-z0-9._-]{1,80}");

    private final RestClient qwenTranslationRestClient;
    private final QwenTranslationProperties properties;

    @Override
    public boolean isAvailable() {
        return properties.usable();
    }

    @Override
    public String translate(String sourceText, TranslationLanguage targetLanguage) {
        if (!properties.usable()) {
            throw new IllegalStateException("Qwen translation is not configured");
        }
        long started = System.nanoTime();
        JsonNode response;
        try {
            response = qwenTranslationRestClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                    .body(new ChatCompletionRequest(
                            properties.model(),
                            List.of(new Message("user", sourceText)),
                            new TranslationOptions("auto", targetLanguage.providerName())
                    ))
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException exception) {
            log.warn("Qwen translation provider failure httpStatus={} errorCode={} model={} elapsedMs={}",
                    exception.getStatusCode().value(), providerErrorCode(exception.getResponseBodyAsString()),
                    properties.model(), elapsedMillis(started));
            throw exception;
        } catch (ResourceAccessException exception) {
            Throwable cause = exception.getMostSpecificCause();
            log.warn("Qwen translation provider unreachable causeType={} model={} elapsedMs={}",
                    cause.getClass().getSimpleName(), properties.model(), elapsedMillis(started));
            throw exception;
        }
        String text = response == null ? null
                : response.path("choices").path(0).path("message").path("content").asText(null);
        log.info("Qwen translation provider call outcome={} model={} targetLanguage={} elapsedMs={}",
                text == null || text.isBlank() ? "empty" : "success", properties.model(), targetLanguage.code(),
                elapsedMillis(started));
        return text == null ? null : text.strip();
    }

    /** DashScope 오류 응답의 error.code(OpenAI 호환) 또는 code를 읽음. 403 원인(권한·결제·리전) 구분용. */
    static String providerErrorCode(String body) {
        if (body == null || body.isBlank()) {
            return "unknown";
        }
        try {
            JsonNode root = ERROR_READER.readTree(body);
            String code = root.path("error").path("code").asText(null);
            if (code == null || code.isBlank()) {
                code = root.path("code").asText(null);
            }
            return code != null && SAFE_ERROR_CODE.matcher(code).matches() ? code : "unknown";
        } catch (Exception exception) {
            return "unknown";
        }
    }

    private long elapsedMillis(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    private record ChatCompletionRequest(
            String model,
            List<Message> messages,
            @JsonProperty("translation_options") TranslationOptions translationOptions
    ) {
    }

    private record Message(String role, String content) {
    }

    private record TranslationOptions(
            @JsonProperty("source_lang") String sourceLang,
            @JsonProperty("target_lang") String targetLang
    ) {
    }
}
