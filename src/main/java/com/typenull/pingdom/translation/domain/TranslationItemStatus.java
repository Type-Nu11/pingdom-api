package com.typenull.pingdom.translation.domain;

/** 일괄 번역 응답의 항목별 결과. 앱은 FAILED·NOT_FOUND가 아닌 항목의 text를 그대로 표시. */
public enum TranslationItemStatus {
    /** 공급자 번역 결과 또는 저장된 같은 원문 버전의 번역. */
    TRANSLATED,
    /** 원문과 대상 언어가 같거나 원문이 비어 있어 원문을 그대로 반환. */
    ORIGINAL,
    /** 공급자를 호출하지 않고 기존 현지화 표기(장소 영문명 등)를 반환. */
    LOCALIZED,
    /** 콘텐츠가 없거나 요청자가 조회할 수 없음. text는 null. */
    NOT_FOUND,
    /** 번역 공급자 실패·시간 초과. text에 원문을 담아 앱이 원문을 표시. */
    FAILED
}
