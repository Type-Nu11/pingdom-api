package com.typenull.pingdom.translation.domain;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 주소 번역문이 원문의 번지·건물 번호·우편번호를 모두 보존했는지 검사.
 * 원문의 숫자 묶음(예: 123-4의 123과 4)이 번역문에 같은 개수 이상 그대로 있어야 통과.
 */
public final class AddressNumberGuard {

    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private AddressNumberGuard() {
    }

    public static boolean preserves(String sourceText, String translatedText) {
        Map<String, Integer> required = countDigitRuns(sourceText);
        Map<String, Integer> actual = countDigitRuns(translatedText);
        return required.entrySet().stream()
                .allMatch(entry -> actual.getOrDefault(entry.getKey(), 0) >= entry.getValue());
    }

    private static Map<String, Integer> countDigitRuns(String text) {
        Map<String, Integer> counts = new HashMap<>();
        if (text == null) {
            return counts;
        }
        Matcher matcher = DIGITS.matcher(text);
        while (matcher.find()) {
            counts.merge(matcher.group(), 1, Integer::sum);
        }
        return counts;
    }
}
