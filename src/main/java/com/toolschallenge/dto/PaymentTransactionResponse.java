package com.toolschallenge.dto;

public record PaymentTransactionResponse(
        String cartao,
        String id,
        PaymentDescriptionResponse descricao,
        PaymentMethodDto formaPagamento) {
}
