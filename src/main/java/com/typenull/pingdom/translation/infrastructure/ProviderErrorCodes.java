package com.typenull.pingdom.translation.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.regex.Pattern;

/**
 * 번역 공급자 오류 응답에서 로그에 남길 오류 코드만 추출.
 * 오류 메시지에는 원문이 섞일 수 있으므로 코드 형식(영숫자·{@code ._-})만 허용.
 */
public final class ProviderErrorCodes {

    private static final ObjectMapper READER = new ObjectMapper();
    private static final Pattern SAFE_CODE = Pattern.compile("[A-Za-z0-9._-]{1,80}");
    private static final String UNKNOWN = "unknown";

    private ProviderErrorCodes() {
    }

    /** DashScope는 error.code(문자열), Gemini는 error.status(PERMISSION_DENIED 등)를 사용. */
    public static String extract(String body) {
        if (body == null || body.isBlank()) {
            return UNKNOWN;
        }
        try {
            JsonNode root = READER.readTree(body);
            JsonNode error = root.path("error");
            for (JsonNode candidate : new JsonNode[] {error.path("code"), error.path("status"), root.path("code")}) {
                if (candidate.isTextual() && SAFE_CODE.matcher(candidate.asText()).matches()) {
                    return candidate.asText();
                }
            }
            return UNKNOWN;
        } catch (Exception exception) {
            return UNKNOWN;
        }
    }
}
