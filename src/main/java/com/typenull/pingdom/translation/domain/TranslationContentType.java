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
            TranslationField.ROAD_ADDRESS,
            TranslationField.JIBUN_ADDRESS,
            TranslationField.DESCRIPTION,
            TranslationField.TOURIST_SUMMARY
    )),
    /** 장소 리뷰. 커뮤니티 댓글(COMMENT)과 다른 데이터이며 ID 공간도 다름. */
    PLACE_REVIEW(EnumSet.of(TranslationField.CONTENT));

    private final Set<TranslationField> fields;

    TranslationContentType(Set<TranslationField> fields) {
        this.fields = fields;
    }

    public boolean supports(TranslationField field) {
        return field != null && fields.contains(field);
    }
}
