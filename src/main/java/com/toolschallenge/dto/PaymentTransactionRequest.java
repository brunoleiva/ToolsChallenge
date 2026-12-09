package com.toolschallenge.dto;

public record PaymentTransactionRequest(
        String cartao,
        String id,
        PaymentDescriptionRequest descricao,
        PaymentMethodDto formaPagamento) {
}
