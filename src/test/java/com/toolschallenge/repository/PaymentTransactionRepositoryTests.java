package com.toolschallenge.repository;

import com.toolschallenge.model.PaymentStatus;
import com.toolschallenge.model.PaymentTransaction;
import com.toolschallenge.model.PaymentType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class PaymentTransactionRepositoryTests {

    @Autowired
    private PaymentTransactionRepository repository;

    @Test
    void shouldPersistAndRetrievePayment() {
        PaymentTransaction payment = createPayment("100023568900001");
        repository.saveAndFlush(payment);

        PaymentTransaction saved = repository.findById(payment.getId()).orElseThrow();

        assertThat(saved.getId()).isEqualTo(payment.getId());
        assertThat(saved.getCard()).isEqualTo(payment.getCard());
        assertThat(saved.getAmount()).isEqualByComparingTo("500.50");
        assertThat(saved.getDateTime()).isEqualTo(payment.getDateTime());
        assertThat(saved.getMerchant()).isEqualTo(payment.getMerchant());
        assertThat(saved.getNsu()).isEqualTo(payment.getNsu());
        assertThat(saved.getAuthorizationCode()).isEqualTo(payment.getAuthorizationCode());
        assertThat(saved.getStatus()).isEqualTo(PaymentStatus.AUTHORIZED);
        assertThat(saved.getPaymentType()).isEqualTo(PaymentType.CASH);
        assertThat(saved.getInstallments()).isEqualTo(1);
    }

    @Test
    void shouldRejectDuplicateTransactionId() {
        String id = "100023568900002";
        repository.saveAndFlush(createPayment(id));

        assertThatThrownBy(() -> repository.saveAndFlush(createPayment(id)))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(repository.findById(id)).isPresent();
    }

    private PaymentTransaction createPayment(String id) {
        return new PaymentTransaction(id, "4444********1234", new BigDecimal("500.50"),
                LocalDateTime.of(2021, 5, 1, 18, 30), "PetShop Mundo cão",
                "1234567890", "147258369", PaymentStatus.AUTHORIZED, PaymentType.CASH, 1);
    }
}
