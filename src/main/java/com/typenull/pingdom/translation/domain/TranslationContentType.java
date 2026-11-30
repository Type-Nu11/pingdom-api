package com.typenull.pingdom.translation.domain;

import java.util.EnumSet;
import java.util.Set;

/** 번역 대상 콘텐츠 종류와 종류별로 허용되는 자유 입력 필드. */
public enum TranslationContentType {
    POST(EnumSet.of(TranslationField.TITLE, TranslationField.CONTENT)),
    COMMENT(EnumSet.of(TranslationField.CONTENT)),
    PLACE(EnumSet.of(
            TranslationField.NAME,
            TranslationField.ADDRESS,
            TranslationField.DESCRIPTION,
            TranslationField.TOURIST_SUMMARY
    ));

    private final Set<TranslationField> fields;

    TranslationContentType(Set<TranslationField> fields) {
        this.fields = fields;
    }

    public boolean supports(TranslationField field) {
        return field != null && fields.contains(field);
    }
}
