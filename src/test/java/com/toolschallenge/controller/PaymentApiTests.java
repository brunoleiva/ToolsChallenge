package com.toolschallenge.controller;

import com.toolschallenge.repository.PaymentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:toolschallenge-api-test;DB_CLOSE_DELAY=-1")
class PaymentApiTests {

    private static final String PATH = "/api/v1/pagamentos";
    private final HttpClient client = HttpClient.newHttpClient();
    private final JsonMapper mapper = JsonMapper.builder().build();

    @LocalServerPort
    private int port;

    @Autowired
    private PaymentTransactionRepository repository;

    @BeforeEach
    void clearDatabase() {
        repository.deleteAll();
    }

    @ParameterizedTest
    @CsvSource({"AVISTA,1", "PARCELADO LOJA,2", "PARCELADO EMISSOR,3"})
    void shouldAuthorizeAndRetrievePayment(String type, String installments) throws Exception {
        var created = send("POST", PATH, payment("001", "1234", type, installments));
        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode transaction = json(created).path("transacao");
        JsonNode description = transaction.path("descricao");
        assertThat(transaction.path("id").asText()).isEqualTo("001");
        assertThat(transaction.path("cartao").asText()).isEqualTo("4444********1234");
        assertThat(description.path("valor").isTextual()).isTrue();
        assertThat(description.path("valor").asText()).isEqualTo("500.50");
        assertThat(description.path("dataHora").asText()).isEqualTo("01/05/2021 18:30:00");
        assertThat(description.path("estabelecimento").asText()).isEqualTo("PetShop Mundo cão");
        assertThat(description.path("status").asText()).isEqualTo("AUTORIZADO");
        assertThat(description.path("nsu").asText()).matches("[0-9]{10}");
        assertThat(description.path("codigoAutorizacao").asText()).matches("[0-9]{9}");
        assertThat(transaction.path("formaPagamento").path("tipo").asText()).isEqualTo(type);
        assertThat(transaction.path("formaPagamento").path("parcelas").isTextual()).isTrue();
        assertThat(transaction.path("formaPagamento").path("parcelas").asText()).isEqualTo(installments);

        URI location = URI.create(created.headers().firstValue("Location").orElseThrow());
        assertThat(location.getPath()).isEqualTo(PATH + "/001");
        var found = send("GET", location.getPath(), null);
        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(json(found)).isEqualTo(json(created));
    }

    @Test
    void shouldDenyPaymentAndKeepItAvailableForQuery() throws Exception {
        var denied = send("POST", PATH, payment("denied", "0000", "AVISTA", "1"));
        assertThat(denied.statusCode()).isEqualTo(201);
        var description = json(denied).path("transacao").path("descricao");
        assertThat(description.path("status").asText()).isEqualTo("NEGADO");
        assertThat(description.path("codigoAutorizacao").isNull()).isTrue();
        assertThat(json(send("GET", PATH + "/denied", null))).isEqualTo(json(denied));
        assertThat(send("POST", PATH + "/denied/estorno", null).statusCode()).isEqualTo(409);
        assertThat(json(send("GET", PATH + "/denied", null))).isEqualTo(json(denied));
    }

    @Test
    void shouldRefundAndPreserveOriginalPaymentData() throws Exception {
        var created = send("POST", PATH, payment("refund", "1234", "AVISTA", "1"));
        assertThat(created.statusCode()).isEqualTo(201);
        var refunded = send("POST", PATH + "/refund/estorno", null);
        assertThat(refunded.statusCode()).isEqualTo(200);
        var original = json(created).path("transacao");
        var canceled = json(refunded).path("transacao");
        var originalDescription = original.path("descricao");
        var canceledDescription = canceled.path("descricao");
        assertThat(canceled.path("id")).isEqualTo(original.path("id"));
        assertThat(canceled.path("cartao")).isEqualTo(original.path("cartao"));
        assertThat(canceled.path("formaPagamento")).isEqualTo(original.path("formaPagamento"));
        for (String field : new String[]{"valor", "dataHora", "estabelecimento", "nsu", "codigoAutorizacao"}) {
            assertThat(canceledDescription.path(field)).isEqualTo(originalDescription.path(field));
        }
        assertThat(canceledDescription.path("status").asText()).isEqualTo("CANCELADO");
        assertThat(json(send("GET", PATH + "/refund", null))).isEqualTo(json(refunded));
        assertThat(send("POST", PATH + "/refund/estorno", null).statusCode()).isEqualTo(409);
        assertThat(json(send("GET", PATH + "/refund", null))).isEqualTo(json(refunded));
    }

    @Test
    void shouldListAllPaymentsAndReturnEmptyArrayWhenThereAreNone() throws Exception {
        var empty = send("GET", PATH, null);
        assertThat(empty.statusCode()).isEqualTo(200);
        assertThat(json(empty).isArray()).isTrue();
        assertThat(json(empty).size()).isZero();

        var second = send("POST", PATH, payment("b", "0000", "AVISTA", "1"));
        var first = send("POST", PATH, payment("a", "1234", "AVISTA", "1"));
        var third = send("POST", PATH, payment("c", "1234", "PARCELADO LOJA", "2"));
        assertThat(third.statusCode()).isEqualTo(201);
        var canceled = send("POST", PATH + "/c/estorno", null);
        assertThat(canceled.statusCode()).isEqualTo(200);
        assertThat(first.statusCode()).isEqualTo(201);
        assertThat(second.statusCode()).isEqualTo(201);
        var response = send("GET", PATH, null);
        assertThat(response.statusCode()).isEqualTo(200);
        var list = json(response);
        assertThat(list.size()).isEqualTo(3);
        assertThat(list.get(0)).isEqualTo(json(first));
        assertThat(list.get(1)).isEqualTo(json(second));
        assertThat(list.get(2)).isEqualTo(json(canceled));
    }

    @Test
    void shouldRejectDuplicateIdWithoutChangingTheOriginal() throws Exception {
        var created = send("POST", PATH, payment("duplicate", "1234", "AVISTA", "1"));
        assertThat(created.statusCode()).isEqualTo(201);
        var duplicate = send("POST", PATH, payment("duplicate", "0000", "AVISTA", "1"));
        assertThat(duplicate.statusCode()).isEqualTo(409);
        assertThat(json(send("GET", PATH + "/duplicate", null))).isEqualTo(json(created));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void shouldReturnNotFoundForUnknownId() throws Exception {
        assertThat(send("GET", PATH + "/missing", null).statusCode()).isEqualTo(404);
        assertThat(send("POST", PATH + "/missing/estorno", null).statusCode()).isEqualTo(404);
    }

    @Test
    void shouldRejectInvalidRequestAndMalformedJson() throws Exception {
        for (String invalid : new String[]{"{}", "{", "null", payment("invalid", "1234", "AVISTA", "2"),
                payment("invalid", "1234", "AVISTA", "1").replace("500.50", "0.00")}) {
            var response = send("POST", PATH, invalid);
            assertThat(response.statusCode()).isEqualTo(400);
            assertThat(json(response).path("detail").asText()).isNotBlank();
        }
        assertThat(repository.count()).isZero();
    }

    @Test
    void shouldRejectFullCardNumberWithoutEchoingOrStoringIt() throws Exception {
        String fullCard = "4444111122221234";
        var response = send("POST", PATH, payment("full-card", "1234", "AVISTA", "1")
                .replace("4444********1234", fullCard));
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).doesNotContain(fullCard);
        assertThat(repository.count()).isZero();
    }

    @Test
    void shouldPreventConcurrentDuplicatePayments() throws Exception {
        var request = buildRequest("POST", PATH, payment("race", "1234", "AVISTA", "1"));
        var first = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var second = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        assertThat(new int[]{first.get(20, TimeUnit.SECONDS).statusCode(), second.get(20, TimeUnit.SECONDS).statusCode()})
                .containsExactlyInAnyOrder(201, 409);
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void shouldPreventConcurrentRefunds() throws Exception {
        assertThat(send("POST", PATH, payment("race-refund", "1234", "AVISTA", "1")).statusCode()).isEqualTo(201);
        var request = buildRequest("POST", PATH + "/race-refund/estorno", null);
        var first = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var second = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        assertThat(new int[]{first.get(20, TimeUnit.SECONDS).statusCode(), second.get(20, TimeUnit.SECONDS).statusCode()})
                .containsExactlyInAnyOrder(200, 409);
        assertThat(json(send("GET", PATH + "/race-refund", null)).path("transacao")
                .path("descricao").path("status").asText()).isEqualTo("CANCELADO");
    }

    private String payment(String id, String cardEnding, String type, String installments) {
        return """
                {"transacao":{"cartao":"4444********%s","id":"%s",
                  "descricao":{"valor":"500.50","dataHora":"01/05/2021 18:30:00","estabelecimento":"PetShop Mundo cão"},
                  "formaPagamento":{"tipo":"%s","parcelas":"%s"}}}
                """.formatted(cardEnding, id, type, installments);
    }

    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        return client.send(buildRequest(method, path, body), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest buildRequest(String method, String path, String body) {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20));
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        return builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build();
    }

    private JsonNode json(HttpResponse<String> response) {
        return mapper.readTree(response.body());
    }
}
