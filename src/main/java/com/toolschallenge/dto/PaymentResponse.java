package com.toolschallenge.dto;

public record PaymentResponse(Transaction transacao) {

    public record Transaction(String cartao, String id, Description descricao,
                              PaymentMethodDto formaPagamento) {
    }

    public record Description(String valor, String dataHora, String estabelecimento,
                              String nsu, String codigoAutorizacao, String status) {
    }
}
