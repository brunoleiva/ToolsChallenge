package com.toolschallenge.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentTypeTests {

    @ParameterizedTest
    @CsvSource({"CASH, AVISTA", "STORE_INSTALLMENTS, PARCELADO LOJA",
            "ISSUER_INSTALLMENTS, PARCELADO EMISSOR"})
    void shouldMapPaymentType(PaymentType type, String value) {
        assertThat(type.getValue()).isEqualTo(value);
        assertThat(PaymentType.fromValue(value)).contains(type);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"CASH", "PARCELADO", "avista"})
    void shouldNotMapUnsupportedPaymentType(String value) {
        assertThat(PaymentType.fromValue(value)).isEmpty();
    }
}
