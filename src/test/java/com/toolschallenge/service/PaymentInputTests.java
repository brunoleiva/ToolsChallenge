package com.toolschallenge.service;

import com.toolschallenge.dto.PaymentDescriptionRequest;
import com.toolschallenge.dto.PaymentMethodDto;
import com.toolschallenge.dto.PaymentRequest;
import com.toolschallenge.dto.PaymentTransactionRequest;
import com.toolschallenge.exception.PaymentException;
import com.toolschallenge.model.PaymentType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentInputTests {

    @ParameterizedTest
    @CsvSource({"AVISTA,1,CASH", "PARCELADO LOJA,2,STORE_INSTALLMENTS",
            "PARCELADO EMISSOR,3,ISSUER_INSTALLMENTS"})
    void shouldParseValidPayment(String type, String installments, PaymentType expected) {
        PaymentInput input = PaymentInput.from(request("500.50", "01/05/2021 18:30:00", type, installments));

        assertThat(input.id()).isEqualTo("100023568900001");
        assertThat(input.amount()).isEqualByComparingTo("500.50");
        assertThat(input.dateTime()).isEqualTo(LocalDateTime.of(2021, 5, 1, 18, 30));
        assertThat(input.paymentType()).isEqualTo(expected);
        assertThat(input.installments()).isEqualTo(Integer.parseInt(installments));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"0", "-1.00", "1.001", "1,50", "NaN", "1E3", "100000000000000000"})
    void shouldRejectInvalidAmount(String amount) {
        assertInvalid(request(amount, "01/05/2021 18:30:00", "AVISTA", "1"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"31/02/2021 18:30:00", "01/05/2021 24:00:00", "2021-05-01",
            "01/05/0000 18:30:00", "01/05/-0001 18:30:00", "01/05/+10000 18:30:00", "01/05/+02021 18:30:00",
            "29/02/2021 18:30:00"})
    void shouldRejectInvalidDate(String date) {
        assertInvalid(request("500.50", date, "AVISTA", "1"));
    }

    @ParameterizedTest
    @CsvSource({"0.01,0.01", "1,1.00", "1.2,1.20", "99999999999999999.99,99999999999999999.99"})
    void shouldPreserveFinancialPrecision(String value, String expected) {
        var input = PaymentInput.from(request(value, "29/02/2024 18:30:00", "AVISTA", "1"));
        assertThat(input.amount().toPlainString()).isEqualTo(expected);
        assertThat(input.dateTime()).isEqualTo(LocalDateTime.of(2024, 2, 29, 18, 30));
    }

    @ParameterizedTest
    @CsvSource({"AVISTA,0", "AVISTA,2", "AVISTA,-1", "PARCELADO LOJA,1",
            "PARCELADO EMISSOR,0", "PARCELADO EMISSOR,abc", "OUTRO,1", "AVISTA,2147483648"})
    void shouldRejectInvalidPaymentMethod(String type, String installments) {
        assertInvalid(request("500.50", "01/05/2021 18:30:00", type, installments));
    }

    @Test
    void shouldRejectMissingTransaction() {
        assertInvalid(null);
        assertInvalid(new PaymentRequest(null));
    }

    @Test
    void shouldRejectUnmaskedCard() {
        var valid = request("500.50", "01/05/2021 18:30:00", "AVISTA", "1").transacao();
        assertInvalid(new PaymentRequest(new PaymentTransactionRequest("4444111122221234", valid.id(),
                valid.descricao(), valid.formaPagamento())));
    }

    @Test
    void shouldRejectIdAndMerchantAboveTheirLengthLimits() {
        var valid = request("500.50", "01/05/2021 18:30:00", "AVISTA", "1").transacao();
        assertInvalid(new PaymentRequest(new PaymentTransactionRequest(valid.cartao(), "a".repeat(256),
                valid.descricao(), valid.formaPagamento())));
        assertInvalid(new PaymentRequest(new PaymentTransactionRequest(valid.cartao(), valid.id(),
                new PaymentDescriptionRequest("500.50", "01/05/2021 18:30:00", "a".repeat(256)),
                valid.formaPagamento())));
    }

    @Test
    void shouldAcceptIdAndMerchantAtTheirLengthLimits() {
        var valid = request("500.50", "01/05/2021 18:30:00", "AVISTA", "1").transacao();
        String id = "a".repeat(255);
        String merchant = "a".repeat(255);
        var input = PaymentInput.from(new PaymentRequest(new PaymentTransactionRequest(valid.cartao(), id,
                new PaymentDescriptionRequest("500.50", "01/05/2021 18:30:00", merchant),
                valid.formaPagamento())));
        assertThat(input.id()).isEqualTo(id);
        assertThat(input.merchant()).isEqualTo(merchant);
    }

    @Test
    void shouldRejectMissingIdMerchantAndNestedObjects() {
        var valid = request("500.50", "01/05/2021 18:30:00", "AVISTA", "1").transacao();
        assertInvalid(new PaymentRequest(new PaymentTransactionRequest(valid.cartao(), " ",
                valid.descricao(), valid.formaPagamento())));
        assertInvalid(new PaymentRequest(new PaymentTransactionRequest(valid.cartao(), valid.id(),
                new PaymentDescriptionRequest("500.50", "01/05/2021 18:30:00", " "), valid.formaPagamento())));
        assertInvalid(new PaymentRequest(new PaymentTransactionRequest(valid.cartao(), valid.id(),
                null, valid.formaPagamento())));
        assertInvalid(new PaymentRequest(new PaymentTransactionRequest(valid.cartao(), valid.id(),
                valid.descricao(), null)));
    }

    private void assertInvalid(PaymentRequest request) {
        assertThatThrownBy(() -> PaymentInput.from(request))
                .isInstanceOfSatisfying(PaymentException.class,
                        exception -> assertThat(exception.getReason()).isEqualTo(PaymentException.Reason.INVALID_REQUEST));
    }

    private PaymentRequest request(String amount, String date, String type, String installments) {
        return new PaymentRequest(new PaymentTransactionRequest("4444********1234", "100023568900001",
                new PaymentDescriptionRequest(amount, date, "PetShop Mundo cão"),
                new PaymentMethodDto(type, installments)));
    }
}
