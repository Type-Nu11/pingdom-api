package com.typenull.pingdom.translation.domain.exception;

import com.typenull.pingdom.shared.exception.DomainException;

public class TranslationException extends DomainException {

    public TranslationException(TranslationErrorCode errorCode) {
        super(errorCode);
    }
}
