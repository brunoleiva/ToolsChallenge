package com.toolschallenge.exception;

public class PaymentException extends RuntimeException {

    public enum Reason {
        INVALID_REQUEST, NOT_FOUND, CONFLICT
    }

    private final Reason reason;

    private PaymentException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public static PaymentException invalid(String message) {
        return new PaymentException(Reason.INVALID_REQUEST, message);
    }

    public static PaymentException notFound() {
        return new PaymentException(Reason.NOT_FOUND, "Não encontramos uma transação com esse ID. Confira o identificador e tente novamente.");
    }

    public static PaymentException conflict(String message) {
        return new PaymentException(Reason.CONFLICT, message);
    }

    public Reason getReason() {
        return reason;
    }
}
