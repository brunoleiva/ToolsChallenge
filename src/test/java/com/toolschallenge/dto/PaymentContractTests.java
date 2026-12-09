package com.toolschallenge.dto;

import com.toolschallenge.model.PaymentStatus;
import com.toolschallenge.model.PaymentType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentContractTests {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @ParameterizedTest
    @CsvSource({"AVISTA, 1", "PARCELADO LOJA, 2", "PARCELADO EMISSOR, 3"})
    void shouldReadAndWritePaymentRequest(String type, String installments) {
        String json = """
                {
                  "transacao": {
                    "cartao": "4444********1234",
                    "id": "100023568900001",
                    "descricao": {
                      "valor": "500.50",
                      "dataHora": "01/05/2021 18:30:00",
                      "estabelecimento": "PetShop Mundo cão"
                    },
                    "formaPagamento": {"tipo": "%s", "parcelas": "%s"}
                  }
                }
                """.formatted(type, installments);

        PaymentRequest request = mapper.readValue(json, PaymentRequest.class);
        PaymentTransactionRequest transaction = request.transacao();

        assertThat(transaction.id()).isEqualTo("100023568900001");
        assertThat(transaction.cartao()).isEqualTo("4444********1234");
        assertThat(transaction.descricao()).isEqualTo(new PaymentDescriptionRequest(
                "500.50", "01/05/2021 18:30:00", "PetShop Mundo cão"));
        assertThat(transaction.formaPagamento()).isEqualTo(new PaymentMethodDto(type, installments));
        assertThat(mapper.readTree(mapper.writeValueAsString(request)))
                .isEqualTo(mapper.readTree(json));
    }

    @ParameterizedTest
    @CsvSource({"AUTHORIZED, AUTORIZADO", "DENIED, NEGADO", "CANCELED, CANCELADO"})
    void shouldWritePaymentAndRefundResponses(PaymentStatus status, String expectedStatus) {
        String authorizationCode = status == PaymentStatus.DENIED ? null : "147258369";
        PaymentResponse response = new PaymentResponse(new PaymentTransactionResponse(
                "4444********1234", "100023568900001",
                new PaymentDescriptionResponse("500.50", "01/05/2021 18:30:00",
                        "PetShop Mundo cão", "1234567890", authorizationCode, status.getValue()),
                new PaymentMethodDto(PaymentType.CASH.getValue(), "1")));

        String expected = """
                {
                  "transacao": {
                    "cartao": "4444********1234",
                    "id": "100023568900001",
                    "descricao": {
                      "valor": "500.50",
                      "dataHora": "01/05/2021 18:30:00",
                      "estabelecimento": "PetShop Mundo cão",
                      "nsu": "1234567890",
                      "codigoAutorizacao": %s,
                      "status": "%s"
                    },
                    "formaPagamento": {"tipo": "AVISTA", "parcelas": "1"}
                  }
                }
                """.formatted(authorizationCode == null ? "null" : "\"" + authorizationCode + "\"",
                expectedStatus);

        assertThat(mapper.readTree(mapper.writeValueAsString(response)))
                .isEqualTo(mapper.readTree(expected));
        assertThat(mapper.readValue(expected, PaymentResponse.class)).isEqualTo(response);
    }
}
