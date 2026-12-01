package com.typenull.pingdom.translation.infrastructure.bedrock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.typenull.pingdom.translation.domain.TranslationLanguage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.AccessDeniedException;
import software.amazon.awssdk.services.bedrockruntime.model.ContentBlock;
import software.amazon.awssdk.services.bedrockruntime.model.ConversationRole;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseOutput;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseRequest;
import software.amazon.awssdk.services.bedrockruntime.model.ConverseResponse;
import software.amazon.awssdk.services.bedrockruntime.model.Message;
import software.amazon.awssdk.services.bedrockruntime.model.StopReason;

class BedrockTranslationClientTest {

    private final BedrockRuntimeClient bedrock = mock(BedrockRuntimeClient.class);

    @Test
    void sendsSourceAsUserMessageToNovaMicroWithTranslationOnlySystemPrompt() {
        when(bedrock.converse(any(ConverseRequest.class)))
                .thenReturn(response(StopReason.END_TURN, " 10 Exco-ro, Buk-gu, Daegu "));
        BedrockTranslationClient client = new BedrockTranslationClient(bedrock, properties(true));

        String translated = client.translate("대구광역시 북구 엑스코로 10", TranslationLanguage.EN);

        ArgumentCaptor<ConverseRequest> captor = ArgumentCaptor.forClass(ConverseRequest.class);
        org.mockito.Mockito.verify(bedrock).converse(captor.capture());
        ConverseRequest request = captor.getValue();
        assertThat(translated).isEqualTo("10 Exco-ro, Buk-gu, Daegu");
        assertThat(request.modelId()).isEqualTo("amazon.nova-micro-v1:0");
        assertThat(request.messages()).singleElement().satisfies(message -> {
            assertThat(message.role()).isEqualTo(ConversationRole.USER);
            assertThat(message.content().getFirst().text()).isEqualTo("대구광역시 북구 엑스코로 10");
        });
        assertThat(request.system().getFirst().text()).contains("Translate the entire user message into English.");
        assertThat(request.inferenceConfig().temperature()).isZero();
    }

    @Test
    void doesNotReturnTruncatedTranslation() {
        when(bedrock.converse(any(ConverseRequest.class))).thenReturn(response(StopReason.MAX_TOKENS, "Half of"));
        BedrockTranslationClient client = new BedrockTranslationClient(bedrock, properties(true));

        assertThat(client.translate("긴 본문", TranslationLanguage.EN)).isNull();
    }

    @Test
    void propagatesAccessDeniedFromBedrock() {
        when(bedrock.converse(any(ConverseRequest.class))).thenThrow(AccessDeniedException.builder()
                .statusCode(403)
                .awsErrorDetails(AwsErrorDetails.builder().errorCode("AccessDeniedException").build())
                .build());
        BedrockTranslationClient client = new BedrockTranslationClient(bedrock, properties(true));

        assertThatThrownBy(() -> client.translate("본문", TranslationLanguage.JA))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void isUnavailableWhenDisabled() {
        assertThat(new BedrockTranslationClient(bedrock, properties(false)).isAvailable()).isFalse();
        assertThat(new BedrockTranslationClient(bedrock, properties(true)).isAvailable()).isTrue();
    }

    @Test
    void defaultsToUsEast1NovaMicroWithInstanceProfileCredentials() {
        BedrockTranslationProperties defaults = new BedrockTranslationProperties(true, null, null, null, null, null);

        assertThat(defaults.region()).isEqualTo("us-east-1");
        assertThat(defaults.modelId()).isEqualTo("amazon.nova-micro-v1:0");
        assertThat(defaults.credentialsProvider()).isEqualTo(BedrockTranslationProperties.INSTANCE_PROFILE);
    }

    private BedrockTranslationProperties properties(boolean enabled) {
        return new BedrockTranslationProperties(enabled, null, null, null, null, null);
    }

    private ConverseResponse response(StopReason stopReason, String text) {
        return ConverseResponse.builder()
                .stopReason(stopReason)
                .output(ConverseOutput.fromMessage(Message.builder()
                        .role(ConversationRole.ASSISTANT)
                        .content(ContentBlock.fromText(text))
                        .build()))
                .build();
    }
}
