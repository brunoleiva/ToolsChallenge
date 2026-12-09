package com.toolschallenge.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentContractTests {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void shouldReadPaymentRequest() {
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
                    "formaPagamento": {"tipo": "AVISTA", "parcelas": "1"}
                  }
                }
                """;

        PaymentRequest.Transaction transaction = mapper.readValue(json, PaymentRequest.class).transacao();

        assertThat(transaction.id()).isEqualTo("100023568900001");
        assertThat(transaction.cartao()).isEqualTo("4444********1234");
        assertThat(transaction.descricao().valor()).isEqualTo("500.50");
        assertThat(transaction.descricao().dataHora()).isEqualTo("01/05/2021 18:30:00");
        assertThat(transaction.descricao().estabelecimento()).isEqualTo("PetShop Mundo cão");
        assertThat(transaction.formaPagamento()).isEqualTo(new PaymentMethodDto("AVISTA", "1"));
    }

    @Test
    void shouldWritePaymentAndRefundResponses() {
        assertResponse("AUTORIZADO");
        assertResponse("CANCELADO");
    }

    private void assertResponse(String status) {
        PaymentResponse response = new PaymentResponse(new PaymentResponse.Transaction(
                "4444********1234", "100023568900001",
                new PaymentResponse.Description("500.50", "01/05/2021 18:30:00",
                        "PetShop Mundo cão", "1234567890", "147258369", status),
                new PaymentMethodDto("AVISTA", "1")));

        JsonNode transaction = mapper.readTree(mapper.writeValueAsString(response)).path("transacao");
        JsonNode description = transaction.path("descricao");
        JsonNode paymentMethod = transaction.path("formaPagamento");

        assertThat(transaction.path("cartao").asText()).isEqualTo("4444********1234");
        assertThat(transaction.path("id").asText()).isEqualTo("100023568900001");
        assertThat(description.path("valor").isTextual()).isTrue();
        assertThat(description.path("valor").asText()).isEqualTo("500.50");
        assertThat(description.path("dataHora").asText()).isEqualTo("01/05/2021 18:30:00");
        assertThat(description.path("estabelecimento").asText()).isEqualTo("PetShop Mundo cão");
        assertThat(description.path("nsu").asText()).isEqualTo("1234567890");
        assertThat(description.path("codigoAutorizacao").asText()).isEqualTo("147258369");
        assertThat(description.path("status").asText()).isEqualTo(status);
        assertThat(paymentMethod.path("tipo").asText()).isEqualTo("AVISTA");
        assertThat(paymentMethod.path("parcelas").isTextual()).isTrue();
        assertThat(paymentMethod.path("parcelas").asText()).isEqualTo("1");
    }
}
