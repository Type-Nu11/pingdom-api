package com.typenull.pingdom.translation.application;

import com.typenull.pingdom.translation.domain.TranslationLanguage;

/** 외부 기계 번역 공급자. 실패는 예외로 알리고 호출 서비스가 항목 단위 FAILED로 변환. */
public interface TranslationProvider {

    /** API 키 누락·비활성화 등으로 호출할 수 없으면 false. */
    boolean isAvailable();

    String translate(String sourceText, TranslationLanguage targetLanguage);
}
