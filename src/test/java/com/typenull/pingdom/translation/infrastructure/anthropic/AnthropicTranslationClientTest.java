package com.typenull.pingdom.translation.infrastructure.anthropic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.typenull.pingdom.translation.domain.TranslationLanguage;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 실제 SDK 직렬화·역직렬화를 검증하기 위해 로컬 HTTP stub에 Messages API 응답을 흉내 냄. */
class AnthropicTranslationClientTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private HttpServer server;
    private AnthropicClient sdk;
    private final AtomicReference<JsonNode> lastRequest = new AtomicReference<>();
    private final AtomicReference<String> lastApiKey = new AtomicReference<>();

    @AfterEach
    void tearDown() {
        if (sdk != null) {
            sdk.close();
        }
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void sendsSourceAsUserMessageToHaikuWithTranslationOnlySystemPrompt() throws IOException {
        AnthropicTranslationClient client = clientRespondingWith(200, message("end_turn", " 10 Exco-ro, Buk-gu, Daegu "));

        String translated = client.translate("대구광역시 북구 엑스코로 10", TranslationLanguage.EN);

        JsonNode request = lastRequest.get();
        assertThat(translated).isEqualTo("10 Exco-ro, Buk-gu, Daegu");
        assertThat(lastApiKey.get()).isEqualTo("test-key");
        assertThat(request.path("model").asText()).isEqualTo("claude-haiku-5-5");
        assertThat(request.path("system").asText()).contains("Translate the entire user message into English.");
        assertThat(request.path("messages").get(0).path("role").asText()).isEqualTo("user");
        assertThat(request.path("messages").get(0).path("content").asText()).isEqualTo("대구광역시 북구 엑스코로 10");
        assertThat(request.path("thinking").path("type").asText()).isEqualTo("disabled");
        assertThat(request.path("output_config").path("effort").asText()).isEqualTo("low");
        assertThat(request.has("temperature")).isFalse();
    }

    @Test
    void doesNotReturnTruncatedOrRefusedTranslation() throws IOException {
        assertThat(clientRespondingWith(200, message("max_tokens", "Half of"))
                .translate("긴 본문", TranslationLanguage.EN)).isNull();
        tearDown();
        assertThat(clientRespondingWith(200, message("refusal", ""))
                .translate("본문", TranslationLanguage.JA)).isNull();
    }

    @Test
    void propagatesProviderHttpFailure() throws IOException {
        AnthropicTranslationClient client = clientRespondingWith(403,
                "{\"type\":\"error\",\"error\":{\"type\":\"permission_error\",\"message\":\"m\"}}");

        assertThatThrownBy(() -> client.translate("본문", TranslationLanguage.EN))
                .isInstanceOf(AnthropicServiceException.class);
    }

    @Test
    void isUnavailableWithoutApiKeyOrWhenDisabled() {
        AnthropicClient unused = AnthropicOkHttpClient.builder().apiKey("x").build();
        try {
            assertThat(new AnthropicTranslationClient(unused, properties(" ", "http://localhost")).isAvailable()).isFalse();
            AnthropicTranslationProperties disabled =
                    new AnthropicTranslationProperties(false, "test-key", null, null, null, null, null);
            assertThat(new AnthropicTranslationClient(unused, disabled).isAvailable()).isFalse();
            assertThat(new AnthropicTranslationProperties(true, "k", null, null, null, null, null).model())
                    .isEqualTo("claude-haiku-5-5");
        } finally {
            unused.close();
        }
    }

    private AnthropicTranslationClient clientRespondingWith(int status, String body) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/messages", exchange -> {
            String apiKey = exchange.getRequestHeaders().getFirst("x-api-key");
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            lastApiKey.set(apiKey != null ? apiKey
                    : authorization == null ? null : authorization.replaceFirst("^Bearer ", ""));
            lastRequest.set(JSON.readTree(exchange.getRequestBody()));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        AnthropicTranslationProperties properties =
                properties("test-key", "http://127.0.0.1:" + server.getAddress().getPort());
        sdk = AnthropicOkHttpClient.builder()
                .apiKey(properties.apiKey())
                .baseUrl(properties.baseUrl())
                .timeout(Duration.ofSeconds(5))
                .maxRetries(0)
                .build();
        return new AnthropicTranslationClient(sdk, properties);
    }

    private AnthropicTranslationProperties properties(String apiKey, String baseUrl) {
        return new AnthropicTranslationProperties(true, apiKey, null, baseUrl, null, 0, null);
    }

    private String message(String stopReason, String text) {
        return """
                {"id":"msg_test","type":"message","role":"assistant","model":"claude-haiku-5-5",
                 "content":[{"type":"text","text":"%s"}],
                 "stop_reason":"%s","stop_sequence":null,
                 "usage":{"input_tokens":10,"output_tokens":5}}
                """.formatted(text, stopReason);
    }
}
