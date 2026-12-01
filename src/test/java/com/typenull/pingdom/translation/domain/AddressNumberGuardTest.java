package com.typenull.pingdom.translation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AddressNumberGuardTest {

    @Test
    void passesWhenAllNumbersArePreservedInAnyOrder() {
        assertThat(AddressNumberGuard.preserves("서울 성동구 성수동2가 273-13", "273-13 Seongsu-dong 2-ga, Seongdong-gu"))
                .isTrue();
    }

    @Test
    void failsWhenSubNumberIsDropped() {
        assertThat(AddressNumberGuard.preserves("연무장길 12-3", "Yeonmujang-gil 12")).isFalse();
    }

    @Test
    void failsWhenRepeatedNumberAppearsFewerTimes() {
        assertThat(AddressNumberGuard.preserves("3길 3", "3-gil")).isFalse();
    }

    @Test
    void passesForAddressWithoutNumbers() {
        assertThat(AddressNumberGuard.preserves("서울 성동구", "Seongdong-gu, Seoul")).isTrue();
    }
}
