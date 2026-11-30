package com.typenull.pingdom.translation.domain;

/** 번역할 수 있는 자유 입력 필드. 콘텐츠 종류별 허용 조합은 {@link TranslationContentType}이 결정. */
public enum TranslationField {
    TITLE,
    CONTENT,
    NAME,
    ADDRESS,
    DESCRIPTION,
    TOURIST_SUMMARY
}
