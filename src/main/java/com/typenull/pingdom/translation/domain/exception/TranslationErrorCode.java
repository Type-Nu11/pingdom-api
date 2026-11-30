package com.typenull.pingdom.translation.domain.exception;

import com.typenull.pingdom.shared.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TranslationErrorCode implements ErrorCode {
    UNSUPPORTED_TRANSLATION_LANGUAGE(HttpStatus.BAD_REQUEST, "지원하지 않는 번역 대상 언어입니다."),
    INVALID_TRANSLATION_FIELD(HttpStatus.BAD_REQUEST, "콘텐츠 종류에서 번역할 수 없는 필드입니다."),
    TRANSLATION_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "번역 기능을 사용할 수 없습니다.");

    private final HttpStatus status;
    private final String message;
}
