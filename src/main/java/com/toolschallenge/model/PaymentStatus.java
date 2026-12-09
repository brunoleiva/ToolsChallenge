package com.toolschallenge.model;

public enum PaymentStatus {
    AUTHORIZED("AUTORIZADO"),
    DENIED("NEGADO"),
    CANCELED("CANCELADO");

    private final String value;

    PaymentStatus(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
