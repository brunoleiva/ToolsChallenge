package com.toolschallenge.service;

import com.toolschallenge.dto.PaymentDescriptionRequest;
import com.toolschallenge.dto.PaymentMethodDto;
import com.toolschallenge.dto.PaymentRequest;
import com.toolschallenge.dto.PaymentTransactionRequest;
import com.toolschallenge.exception.PaymentException;
import com.toolschallenge.model.PaymentStatus;
import com.toolschallenge.model.PaymentTransaction;
import com.toolschallenge.repository.PaymentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class PaymentServiceTests {

    private PaymentTransactionRepository repository;
    private PaymentAuthorizer authorizer;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        repository = mock(PaymentTransactionRepository.class);
        authorizer = mock(PaymentAuthorizer.class);
        service = new PaymentService(repository, authorizer);
    }

    @Test
    void shouldValidateBeforeAccessingRepositoryOrAuthorizer() {
        assertThatThrownBy(() -> service.pay(new PaymentRequest(null)))
                .isInstanceOfSatisfying(PaymentException.class,
                        exception -> assertThat(exception.getReason())
                                .isEqualTo(PaymentException.Reason.INVALID_REQUEST));

        verifyNoInteractions(repository, authorizer);
    }

    @Test
    void shouldRejectDuplicateBeforeAuthorizingOrSaving() {
        when(repository.existsById("001")).thenReturn(true);

        assertThatThrownBy(() -> service.pay(request("1234")))
                .isInstanceOfSatisfying(PaymentException.class,
                        exception -> assertThat(exception.getReason())
                                .isEqualTo(PaymentException.Reason.CONFLICT));

        verify(repository).existsById("001");
        verifyNoMoreInteractions(repository);
        verifyNoInteractions(authorizer);
    }

    @ParameterizedTest
    @CsvSource({"1234,AUTHORIZED", "0000,DENIED"})
    void shouldPersistAuthorizationResult(String ending, PaymentStatus status) {
        when(authorizer.authorize("4444********" + ending)).thenReturn(status);
        when(repository.saveAndFlush(any(PaymentTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0, PaymentTransaction.class));

        var response = service.pay(request(ending));

        var captor = ArgumentCaptor.forClass(PaymentTransaction.class);
        verify(repository).saveAndFlush(captor.capture());
        var saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo("001");
        assertThat(saved.getAmount().toPlainString()).isEqualTo("500.50");
        assertThat(saved.getStatus()).isEqualTo(status);
        assertThat(saved.getNsu()).matches("[0-9]{10}");
        if (status == PaymentStatus.AUTHORIZED) {
            assertThat(saved.getAuthorizationCode()).matches("[0-9]{9}");
        } else {
            assertThat(saved.getAuthorizationCode()).isNull();
        }
        var description = response.transacao().descricao();
        assertThat(description.status()).isEqualTo(status.getValue());
        assertThat(description.nsu()).isEqualTo(saved.getNsu());
        assertThat(description.codigoAutorizacao()).isEqualTo(saved.getAuthorizationCode());
    }

    private PaymentRequest request(String ending) {
        return new PaymentRequest(new PaymentTransactionRequest("4444********" + ending, "001",
                new PaymentDescriptionRequest("500.50", "01/05/2021 18:30:00", "PetShop Mundo cão"),
                new PaymentMethodDto("AVISTA", "1")));
    }
}
