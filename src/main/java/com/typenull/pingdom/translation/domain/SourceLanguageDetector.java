package com.typenull.pingdom.translation.domain;

import java.util.Optional;

/**
 * 문자 체계만으로 원문 언어를 확정할 수 있는 경우를 판별해 같은 언어 번역 과금을 피함.
 * 라틴 문자·한자처럼 여러 언어가 공유하는 문자 체계는 판별하지 않고 공급자 결과로 판단.
 */
public final class SourceLanguageDetector {

    private static final double DOMINANT_RATIO = 0.8;

    private SourceLanguageDetector() {
    }

    public static Optional<TranslationLanguage> detect(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        int letters = 0;
        int hangul = 0;
        int kana = 0;
        int thai = 0;
        int cyrillic = 0;
        for (int index = 0; index < text.length(); ) {
            int codePoint = text.codePointAt(index);
            index += Character.charCount(codePoint);
            if (!Character.isLetter(codePoint)) {
                continue;
            }
            letters++;
            Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
            switch (script) {
                case HANGUL -> hangul++;
                case HIRAGANA, KATAKANA -> kana++;
                case THAI -> thai++;
                case CYRILLIC -> cyrillic++;
                default -> {
                }
            }
        }
        if (letters == 0) {
            return Optional.empty();
        }
        if (dominant(hangul, letters)) {
            return Optional.of(TranslationLanguage.KO);
        }
        // 일본어는 한자와 가나를 섞어 쓰므로 가나가 일부라도 있고 한글이 없으면 일본어로 본다.
        if (kana > 0 && hangul == 0 && kana * 5 >= letters) {
            return Optional.of(TranslationLanguage.JA);
        }
        if (dominant(thai, letters)) {
            return Optional.of(TranslationLanguage.TH);
        }
        if (dominant(cyrillic, letters)) {
            return Optional.of(TranslationLanguage.RU);
        }
        return Optional.empty();
    }

    private static boolean dominant(int count, int letters) {
        return count >= letters * DOMINANT_RATIO;
    }
}
