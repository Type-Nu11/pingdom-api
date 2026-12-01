package com.typenull.pingdom.translation.domain;

/** 번역할 수 있는 자유 입력 필드. 콘텐츠 종류별 허용 조합은 {@link TranslationContentType}이 결정. */
public enum TranslationField {
    TITLE,
    CONTENT,
    NAME,
    ADDRESS,
    ROAD_ADDRESS,
    JIBUN_ADDRESS,
    DESCRIPTION,
    TOURIST_SUMMARY;

    /** 번지·건물 번호처럼 번역 후에도 그대로 남아야 하는 숫자를 가진 주소 필드인지. */
    public boolean isAddress() {
        return this == ADDRESS || this == ROAD_ADDRESS || this == JIBUN_ADDRESS;
    }
}
