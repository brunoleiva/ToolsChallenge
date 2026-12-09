package com.toolschallenge.dto;

public record PaymentRequest(Transaction transacao) {

    public record Transaction(String cartao, String id, Description descricao,
                              PaymentMethodDto formaPagamento) {
    }

    public record Description(String valor, String dataHora, String estabelecimento) {
    }
}
