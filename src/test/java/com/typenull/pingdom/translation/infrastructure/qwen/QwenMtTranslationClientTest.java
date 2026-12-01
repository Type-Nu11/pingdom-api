package com.typenull.pingdom.translation.infrastructure.qwen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.typenull.pingdom.translation.domain.TranslationLanguage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import java.io.IOException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

class QwenMtTranslationClientTest {

    private static final String BASE_URL = "https://dashscope-intl.test/compatible-mode/v1";

    @Test
    void sendsSourceAsTranslationDataWithTargetLanguageOption() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-key"))
                .andExpect(jsonPath("$.model").value("qwen-mt-flash"))
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[0].content").value("루프탑 전망이 좋아요"))
                .andExpect(jsonPath("$.translation_options.source_lang").value("auto"))
                .andExpect(jsonPath("$.translation_options.target_lang").value("Traditional Chinese"))
                .andRespond(withSuccess("""
                        {"choices":[{"message":{"role":"assistant","content":" 屋頂景色很好 "}}]}
                        """, MediaType.APPLICATION_JSON));
        QwenMtTranslationClient client = new QwenMtTranslationClient(builder.build(), properties("test-key"));

        String translated = client.translate("루프탑 전망이 좋아요", TranslationLanguage.ZH_TW);

        assertThat(translated).isEqualTo("屋頂景色很好");
        server.verify();
    }

    @Test
    void propagatesProviderHttpFailure() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/chat/completions"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        QwenMtTranslationClient client = new QwenMtTranslationClient(builder.build(), properties("test-key"));

        assertThatThrownBy(() -> client.translate("본문", TranslationLanguage.EN))
                .isInstanceOf(RestClientResponseException.class);
    }

    @Test
    void extractsOnlySafeProviderErrorCode() {
        assertThat(QwenMtTranslationClient.providerErrorCode(
                "{\"error\":{\"code\":\"AccessDenied.Unpurchased\",\"message\":\"m\",\"type\":\"x\"}}"))
                .isEqualTo("AccessDenied.Unpurchased");
        assertThat(QwenMtTranslationClient.providerErrorCode("{\"code\":\"Arrearage\",\"message\":\"m\"}"))
                .isEqualTo("Arrearage");
        assertThat(QwenMtTranslationClient.providerErrorCode("{\"error\":{\"code\":\"bad code with spaces\"}}"))
                .isEqualTo("unknown");
        assertThat(QwenMtTranslationClient.providerErrorCode("<html>forbidden</html>")).isEqualTo("unknown");
        assertThat(QwenMtTranslationClient.providerErrorCode("")).isEqualTo("unknown");
    }

    @Test
    void propagatesProviderConnectionFailure() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/chat/completions"))
                .andRespond(request -> {
                    throw new IOException("Connection refused");
                });
        QwenMtTranslationClient client = new QwenMtTranslationClient(builder.build(), properties("test-key"));

        assertThatThrownBy(() -> client.translate("본문", TranslationLanguage.EN))
                .isInstanceOf(ResourceAccessException.class);
    }

    @Test
    void isUnavailableWithoutApiKey() {
        QwenMtTranslationClient client = new QwenMtTranslationClient(RestClient.create(), properties(" "));

        assertThat(client.isAvailable()).isFalse();
    }

    private QwenTranslationProperties properties(String apiKey) {
        return new QwenTranslationProperties(true, apiKey, null, BASE_URL, null, null);
    }
}
