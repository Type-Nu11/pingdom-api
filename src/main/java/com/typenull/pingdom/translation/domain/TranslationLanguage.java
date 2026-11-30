package com.typenull.pingdom.translation.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * 앱이 요청할 수 있는 번역 대상 언어. code는 앱 계약 값, providerName은 Qwen-MT translation_options의 언어명.
 * 지원하지 않는 코드는 공급자를 호출하기 전에 요청 오류로 거절.
 */
public enum TranslationLanguage {
    KO("ko", "Korean"),
    EN("en", "English"),
    JA("ja", "Japanese"),
    ZH_CN("zh-CN", "Chinese"),
    ZH_TW("zh-TW", "Traditional Chinese"),
    TH("th", "Thai"),
    VI("vi", "Vietnamese"),
    ID("id", "Indonesian"),
    ES("es", "Spanish"),
    FR("fr", "French"),
    DE("de", "German"),
    RU("ru", "Russian");

    private final String code;
    private final String providerName;

    TranslationLanguage(String code, String providerName) {
        this.code = code;
        this.providerName = providerName;
    }

    public String code() {
        return code;
    }

    public String providerName() {
        return providerName;
    }

    /** 대소문자와 구분자(`_`/`-`) 차이만 허용해 계약 코드로 정규화. */
    public static Optional<TranslationLanguage> fromCode(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String normalized = value.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(language -> language.code.toLowerCase(Locale.ROOT).equals(normalized))
                .findFirst();
    }
}
