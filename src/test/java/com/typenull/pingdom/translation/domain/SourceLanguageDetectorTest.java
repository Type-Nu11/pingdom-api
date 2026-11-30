package com.typenull.pingdom.translation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SourceLanguageDetectorTest {

    @ParameterizedTest
    @CsvSource({
            "'루프탑 전망이 정말 좋아요!', KO",
            "'東京の夜景がきれいでした', JA",
            "'ร้านนี้อร่อยมาก', TH",
            "'Очень вкусно', RU"
    })
    void detectsLanguageWhenScriptIsUnambiguous(String text, TranslationLanguage expected) {
        assertThat(SourceLanguageDetector.detect(text)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Great rooftop view", "很好吃", "12345 !!", "Seoul 맛집 best place to visit today"})
    void doesNotGuessSharedOrMixedScripts(String text) {
        assertThat(SourceLanguageDetector.detect(text)).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    void doesNotGuessBlankText(String text) {
        assertThat(SourceLanguageDetector.detect(text)).isEmpty();
    }
}
