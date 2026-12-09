package com.toolschallenge.model;

import com.toolschallenge.exception.PaymentException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentTransactionTests {

    @Test
    void shouldCancelAuthorizedPaymentWithoutChangingOriginalData() {
        var payment = payment(PaymentStatus.AUTHORIZED);

        payment.cancel();

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CANCELED);
        assertThat(payment.getId()).isEqualTo("001");
        assertThat(payment.getCard()).isEqualTo("4444********1234");
        assertThat(payment.getAmount()).isEqualByComparingTo("500.50");
        assertThat(payment.getDateTime()).isEqualTo(LocalDateTime.of(2021, 5, 1, 18, 30));
        assertThat(payment.getMerchant()).isEqualTo("PetShop Mundo cão");
        assertThat(payment.getNsu()).isEqualTo("1234567890");
        assertThat(payment.getAuthorizationCode()).isEqualTo("147258369");
        assertThat(payment.getPaymentType()).isEqualTo(PaymentType.CASH);
        assertThat(payment.getInstallments()).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"DENIED", "CANCELED"})
    void shouldRejectCancellationWithoutChangingStatus(PaymentStatus status) {
        var payment = payment(status);

        assertThatThrownBy(payment::cancel)
                .isInstanceOfSatisfying(PaymentException.class,
                        exception -> assertThat(exception.getReason())
                                .isEqualTo(PaymentException.Reason.CONFLICT));
        assertThat(payment.getStatus()).isEqualTo(status);
    }

    private PaymentTransaction payment(PaymentStatus status) {
        return new PaymentTransaction("001", "4444********1234", new BigDecimal("500.50"),
                LocalDateTime.of(2021, 5, 1, 18, 30), "PetShop Mundo cão", "1234567890",
                status == PaymentStatus.DENIED ? null : "147258369", status, PaymentType.CASH, 1);
    }
}
