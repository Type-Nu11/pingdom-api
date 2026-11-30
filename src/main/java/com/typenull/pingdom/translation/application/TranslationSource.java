package com.typenull.pingdom.translation.application;

/**
 * 요청자가 조회할 수 있는 원문과 언어별 기존 현지화 표기.
 *
 * @param text 원문. 비어 있을 수 있음
 * @param englishText 공급자 번역보다 우선하는 영문 표기. 없으면 null
 */
public record TranslationSource(String text, String englishText) {

    public static TranslationSource of(String text) {
        return new TranslationSource(text, null);
    }
}
