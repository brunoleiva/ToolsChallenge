package com.toolschallenge.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.List;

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
    void shouldExplainUnsupportedResponseFormat() throws Exception {
        var response = handler.handleException(
                new HttpMediaTypeNotAcceptableException(List.of(MediaType.APPLICATION_JSON)), request());

        assertThat(response.getStatusCode().value()).isEqualTo(406);
        assertThat(response.getHeaders().getAccept()).contains(MediaType.APPLICATION_JSON);
        assertThat(response.getBody()).isInstanceOfSatisfying(ProblemDetail.class, problem -> {
            assertThat(problem.getStatus()).isEqualTo(406);
            assertThat(problem.getTitle()).isEqualTo("Formato de resposta não aceito");
            assertThat(problem.getDetail()).contains("application/json", "Accept");
        });
    }

    @Test
    void shouldExplainRequestSizeLimit() throws Exception {
        var response = handler.handleException(new MaxUploadSizeExceededException(1024), request());

        assertThat(response.getStatusCode().value()).isEqualTo(413);
        assertThat(response.getBody()).isInstanceOfSatisfying(ProblemDetail.class, problem -> {
            assertThat(problem.getStatus()).isEqualTo(413);
            assertThat(problem.getTitle()).isEqualTo("Solicitação muito grande");
            assertThat(problem.getDetail()).contains("Reduza o tamanho");
        });
    }

    @Test
    void shouldGuideUserWhenServiceTimesOut() throws Exception {
        var response = handler.handleException(new AsyncRequestTimeoutException(), request());

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody()).isInstanceOfSatisfying(ProblemDetail.class, problem -> {
            assertThat(problem.getStatus()).isEqualTo(503);
            assertThat(problem.getTitle()).isEqualTo("Serviço indisponível");
            assertThat(problem.getDetail()).contains("Consulte a transação antes de repetir");
        });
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

    private ServletWebRequest request() {
        return new ServletWebRequest(new MockHttpServletRequest(), new MockHttpServletResponse());
    }
}
