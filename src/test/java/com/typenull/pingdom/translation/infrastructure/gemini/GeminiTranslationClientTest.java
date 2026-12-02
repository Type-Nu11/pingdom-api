package com.typenull.pingdom.translation.infrastructure.gemini;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.typenull.pingdom.translation.domain.TranslationLanguage;
import com.typenull.pingdom.translation.infrastructure.ProviderErrorCodes;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

class GeminiTranslationClientTest {

    private static final String BASE_URL = "https://gemini.test/v1beta";

    @Test
    void sendsSourceAsUserTextWithTranslationOnlySystemInstruction() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/models/gemini-test:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-key"))
                .andExpect(jsonPath("$.contents[0].role").value("user"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("대구광역시 북구 엑스코로 10"))
                .andExpect(jsonPath("$.systemInstruction.parts[0].text")
                        .value(Matchers.containsString("Translate the entire user message into Japanese.")))
                .andExpect(jsonPath("$.systemInstruction.role").doesNotExist())
                .andExpect(jsonPath("$.generationConfig.candidateCount").value(1))
                .andRespond(withSuccess("""
                        {"candidates":[{"finishReason":"STOP","content":{"parts":[
                          {"text":"thinking","thought":true},
                          {"text":" 大邱広域市北区エキスコ路10 "}]}}]}
                        """, MediaType.APPLICATION_JSON));
        GeminiTranslationClient client = new GeminiTranslationClient(builder.build(), properties("test-key"));

        String translated = client.translate("대구광역시 북구 엑스코로 10", TranslationLanguage.JA);

        assertThat(translated).isEqualTo("大邱広域市北区エキスコ路10");
        server.verify();
    }

    @Test
    void doesNotReturnTruncatedTranslation() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/models/gemini-test:generateContent"))
                .andRespond(withSuccess("""
                        {"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[{"text":"Half of the"}]}}]}
                        """, MediaType.APPLICATION_JSON));
        GeminiTranslationClient client = new GeminiTranslationClient(builder.build(), properties("test-key"));

        assertThat(client.translate("긴 본문", TranslationLanguage.EN)).isNull();
    }

    @Test
    void propagatesProviderHttpFailureAndReadsGeminiStatusAsErrorCode() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        String body = """
                {"error":{"code":403,"message":"원문 포함 가능","status":"PERMISSION_DENIED"}}
                """;
        server.expect(requestTo(BASE_URL + "/models/gemini-test:generateContent"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON).body(body));
        GeminiTranslationClient client = new GeminiTranslationClient(builder.build(), properties("test-key"));

        assertThatThrownBy(() -> client.translate("본문", TranslationLanguage.EN))
                .isInstanceOf(RestClientResponseException.class);
        assertThat(ProviderErrorCodes.extract(body)).isEqualTo("PERMISSION_DENIED");
    }

    @Test
    void isUnavailableWithoutApiKeyOrWhenDisabled() {
        assertThat(new GeminiTranslationClient(RestClient.create(), properties(" ")).isAvailable()).isFalse();
        GeminiTranslationProperties disabled = new GeminiTranslationProperties(
                false, "test-key", "gemini-test", BASE_URL, null, null, null);
        assertThat(new GeminiTranslationClient(RestClient.create(), disabled).isAvailable()).isFalse();
        assertThat(new GeminiTranslationClient(RestClient.create(), properties("test-key")).isAvailable()).isTrue();
    }

    private GeminiTranslationProperties properties(String apiKey) {
        return new GeminiTranslationProperties(true, apiKey, "gemini-test", BASE_URL, null, null, null);
    }
}
