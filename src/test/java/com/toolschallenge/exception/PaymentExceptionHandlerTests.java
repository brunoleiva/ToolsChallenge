package com.toolschallenge.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentExceptionHandlerTests {

    private final PaymentExceptionHandler handler = new PaymentExceptionHandler();

    @Test
    void shouldGuideUserWhenAnotherRequestUpdatedThePayment() {
        ProblemDetail problem = handler.handleConcurrentUpdate();
        assertThat(problem.getStatus()).isEqualTo(409);
        assertThat(problem.getTitle()).isEqualTo("Conflito na transação");
        assertThat(problem.getDetail()).contains("Consulte o estado atual");
    }

    @Test
    void shouldGuideUserWhenThereIsADataConflict() {
        ProblemDetail problem = handler.handleDataConflict();
        assertThat(problem.getStatus()).isEqualTo(409);
        assertThat(problem.getDetail()).contains("Confira se o ID já está em uso");
    }

    @Test
    void shouldHideInternalErrorDetails() {
        ProblemDetail problem = handler.handleUnexpectedError(
                new IllegalStateException("Informação interna do banco"));
        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(problem.getTitle()).isEqualTo("Erro interno");
        assertThat(problem.getDetail()).contains("Consulte a transação")
                .doesNotContain("Informação interna do banco", "IllegalStateException");
    }
}
