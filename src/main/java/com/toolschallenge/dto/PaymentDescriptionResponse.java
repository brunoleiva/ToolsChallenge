package com.toolschallenge.dto;

public record PaymentDescriptionResponse(
        String valor,
        String dataHora,
        String estabelecimento,
        String nsu,
        String codigoAutorizacao,
        String status) {
}
