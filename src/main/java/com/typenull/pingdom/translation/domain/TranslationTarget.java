package com.typenull.pingdom.translation.domain;

import java.util.Objects;

/** 번역 요청 항목이 가리키는 콘텐츠·필드. */
public record TranslationTarget(TranslationContentType contentType, long contentId, TranslationField field) {

    public TranslationTarget {
        Objects.requireNonNull(contentType, "contentType must not be null");
        Objects.requireNonNull(field, "field must not be null");
    }
}
