package com.typenull.pingdom.translation.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * 번역 결과 재사용 단위. 원문 버전은 원문 SHA-256으로 식별하므로 원문이 수정되면 새 키가 됨.
 */
public record TranslationKey(TranslationTarget target, String sourceHash, TranslationLanguage targetLanguage) {

    public TranslationKey {
        Objects.requireNonNull(target, "target must not be null");
        Objects.requireNonNull(sourceHash, "sourceHash must not be null");
        Objects.requireNonNull(targetLanguage, "targetLanguage must not be null");
    }

    public static TranslationKey of(TranslationTarget target, String sourceText, TranslationLanguage targetLanguage) {
        return new TranslationKey(target, sha256(sourceText), targetLanguage);
    }

    static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
