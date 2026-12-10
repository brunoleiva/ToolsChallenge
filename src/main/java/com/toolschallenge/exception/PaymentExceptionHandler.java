package com.toolschallenge.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

@RestControllerAdvice
public class PaymentExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(PaymentExceptionHandler.class);

    @ExceptionHandler(PaymentException.class)
    public ProblemDetail handlePaymentException(PaymentException exception) {
        HttpStatus status = switch (exception.getReason()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
        };
        return problem(status, exception.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataConflict() {
        return problem(HttpStatus.CONFLICT,
                "Não foi possível registrar a transação. Confira se o ID já está em uso antes de tentar novamente.");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleConcurrentUpdate() {
        return problem(HttpStatus.CONFLICT,
                "Outra solicitação atualizou esta transação. Consulte o estado atual antes de tentar novamente.");
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpectedError(Exception exception) {
        LOGGER.error("Falha inesperada ao processar a solicitação: {}", exception.getClass().getName());
        return problem(HttpStatus.INTERNAL_SERVER_ERROR,
                "Não foi possível concluir a solicitação. Consulte a transação antes de repetir a operação. Se o problema persistir, entre em contato com o suporte.");
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String detail = switch (status.value()) {
            case 400 -> exception instanceof HttpMessageNotReadableException unreadable
                    ? invalidJsonMessage(unreadable)
                    : "Confira os dados da solicitação e tente novamente.";
            case 404 -> "O endereço solicitado não foi encontrado. Confira a URL e tente novamente.";
            case 405 -> "Este endereço não aceita o método HTTP utilizado. Consulte os métodos disponíveis no cabeçalho Allow.";
            case 406 -> "A resposta não está disponível no formato solicitado. Use application/json ou application/problem+json no cabeçalho Accept, conforme a operação.";
            case 413 -> "A solicitação é muito grande. Reduza o tamanho do conteúdo e tente novamente.";
            case 415 -> "Envie o corpo da solicitação em JSON e use Content-Type: application/json.";
            case 503 -> "O serviço está temporariamente indisponível. Consulte a transação antes de repetir a operação.";
            default -> status.is5xxServerError()
                    ? "Não foi possível concluir a solicitação. Consulte a transação antes de repetir a operação."
                    : "Não foi possível atender à solicitação. Confira os dados e o código HTTP retornado.";
        };
        return super.handleExceptionInternal(exception, problem(status, detail), headers, status, request);
    }

    private String invalidJsonMessage(HttpMessageNotReadableException exception) {
        if (exception.getCause() == null) {
            return "Envie os dados da transação no corpo da solicitação, em formato JSON.";
        }
        if (exception.getMostSpecificCause() instanceof UnrecognizedPropertyException) {
            return "A solicitação contém campos não permitidos. Envie apenas os campos de entrada do pagamento; status, NSU e código de autorização são definidos pela aplicação.";
        }
        return "Não foi possível ler os dados do pagamento. Envie um único objeto JSON válido, sem campos repetidos, e informe os valores dos campos como texto entre aspas.";
    }

    private ProblemDetail problem(HttpStatusCode status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(switch (status.value()) {
            case 400 -> "Dados inválidos";
            case 404 -> "Não encontrado";
            case 405 -> "Método não permitido";
            case 406 -> "Formato de resposta não aceito";
            case 409 -> "Conflito na transação";
            case 413 -> "Solicitação muito grande";
            case 415 -> "Formato de conteúdo não suportado";
            case 500 -> "Erro interno";
            case 503 -> "Serviço indisponível";
            default -> "Não foi possível concluir a solicitação";
        });
        return problem;
    }
}
