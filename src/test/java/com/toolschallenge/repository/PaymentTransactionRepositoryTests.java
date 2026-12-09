package com.toolschallenge.repository;

import com.toolschallenge.model.PaymentStatus;
import com.toolschallenge.model.PaymentTransaction;
import com.toolschallenge.model.PaymentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class PaymentTransactionRepositoryTests {

    @Autowired
    private PaymentTransactionRepository repository;

    @BeforeEach
    void clearDatabase() {
        repository.deleteAll();
    }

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

        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.findById(id).orElseThrow().getStatus()).isEqualTo(PaymentStatus.AUTHORIZED);
    }

    @Test
    void shouldRejectStaleUpdateAndPreserveCommittedRefund() {
        String id = "versioned-payment";
        repository.saveAndFlush(createPayment(id));

        // Separate repository calls load detached copies of the same version.
        PaymentTransaction first = repository.findById(id).orElseThrow();
        PaymentTransaction stale = repository.findById(id).orElseThrow();
        assertThat(first).isNotSameAs(stale);

        first.cancel();
        repository.saveAndFlush(first);
        stale.cancel();

        assertThatThrownBy(() -> repository.saveAndFlush(stale))
                .isInstanceOf(OptimisticLockingFailureException.class);

        PaymentTransaction saved = repository.findById(id).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(PaymentStatus.CANCELED);
        assertThat(saved.getAmount()).isEqualByComparingTo("500.50");
        assertThat(saved.getAuthorizationCode()).isEqualTo("147258369");
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void shouldPersistMaximumSupportedAmountWithoutRounding() {
        var amount = new BigDecimal("99999999999999999.99");
        var payment = new PaymentTransaction("maximum", "4444********1234", amount,
                LocalDateTime.of(2021, 5, 1, 18, 30), "PetShop Mundo cão",
                "1234567890", "147258369", PaymentStatus.AUTHORIZED, PaymentType.CASH, 1);

        repository.saveAndFlush(payment);

        assertThat(repository.findById("maximum").orElseThrow().getAmount()).isEqualTo(amount);
    }

    private PaymentTransaction createPayment(String id) {
        return new PaymentTransaction(id, "4444********1234", new BigDecimal("500.50"),
                LocalDateTime.of(2021, 5, 1, 18, 30), "PetShop Mundo cão",
                "1234567890", "147258369", PaymentStatus.AUTHORIZED, PaymentType.CASH, 1);
    }
}
