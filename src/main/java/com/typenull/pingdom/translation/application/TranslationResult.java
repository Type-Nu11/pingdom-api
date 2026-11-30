package com.typenull.pingdom.translation.application;

import com.typenull.pingdom.translation.domain.TranslationItemStatus;
import com.typenull.pingdom.translation.domain.TranslationTarget;

/** 항목별 번역 결과. text는 앱이 표시할 문자열이며 NOT_FOUND이면 null. */
public record TranslationResult(TranslationTarget target, TranslationItemStatus status, String text) {
}
