package com.toolschallenge.model;

import java.util.Arrays;
import java.util.Optional;

public enum PaymentType {
    CASH("AVISTA"),
    STORE_INSTALLMENTS("PARCELADO LOJA"),
    ISSUER_INSTALLMENTS("PARCELADO EMISSOR");

    private final String value;

    PaymentType(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static Optional<PaymentType> fromValue(String value) {
        return Arrays.stream(values())
                .filter(type -> type.value.equals(value))
                .findFirst();
    }
}
