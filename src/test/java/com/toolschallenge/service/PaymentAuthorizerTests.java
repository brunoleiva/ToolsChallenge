package com.toolschallenge.service;

import com.toolschallenge.model.PaymentStatus;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentAuthorizerTests {

    private final PaymentAuthorizer authorizer = new PaymentAuthorizer();

    @ParameterizedTest
    @CsvSource({"4444********1234,AUTHORIZED", "4444********0000,DENIED", "4444********0001,AUTHORIZED"})
    void shouldReturnDeterministicAuthorization(String card, PaymentStatus expected) {
        assertThat(authorizer.authorize(card)).isEqualTo(expected);
        assertThat(authorizer.authorize(card)).isEqualTo(expected);
    }
}
