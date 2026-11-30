package com.typenull.pingdom.translation.application;

import com.typenull.pingdom.translation.domain.TranslationKey;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * 번역 결과 저장과 공급자 호출 claim. 같은 키는 동시에 하나의 claim만 성공해 중복 과금을 막음.
 */
public interface TranslationStore {

    Optional<String> findCompleted(TranslationKey key);

    /** 결과·유효한 claim이 없을 때만 lease 동안 유효한 claim을 획득. */
    Optional<Claim> claim(TranslationKey key, Duration lease);

    /** 자신의 claim이 유효할 때만 완료 결과로 바꾸고 반영 여부를 반환. */
    boolean complete(Claim claim, String translatedText);

    /** 공급자 실패 시 claim을 즉시 해제해 다음 요청이 재시도할 수 있게 함. */
    void release(Claim claim);

    record Claim(long id, UUID token) {
    }
}
