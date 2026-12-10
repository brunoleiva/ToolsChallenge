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
import tools.jackson.databind.node.ObjectNode;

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
        assertThat(description.path("nsu").asText()).matches("[0-9]{10}");
        assertThat(description.path("codigoAutorizacao").asText()).matches("[0-9]{9}");

        String expected = """
                {"transacao":{"cartao":"4444********1234","id":"001",
                  "descricao":{"valor":"500.50","dataHora":"01/05/2021 18:30:00",
                    "estabelecimento":"PetShop Mundo cão","nsu":"%s",
                    "codigoAutorizacao":"%s","status":"AUTORIZADO"},
                  "formaPagamento":{"tipo":"%s","parcelas":"%s"}}}
                """.formatted(description.path("nsu").asText(),
                description.path("codigoAutorizacao").asText(), type, installments);
        assertThat(json(created)).isEqualTo(mapper.readTree(expected));
        assertThat(created.headers().firstValue("Content-Type").orElseThrow())
                .startsWith("application/json");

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
        assertProblem(send("POST", PATH + "/denied/estorno", null), 409,
                "Este pagamento não foi autorizado e, por isso, não pode ser estornado.");
        assertThat(json(send("GET", PATH + "/denied", null))).isEqualTo(json(denied));
    }

    @ParameterizedTest
    @CsvSource({"AVISTA,1", "PARCELADO LOJA,2", "PARCELADO EMISSOR,3"})
    void shouldRefundAndPreserveOriginalPaymentData(String type, String installments) throws Exception {
        var created = send("POST", PATH, payment("refund", "1234", type, installments));
        assertThat(created.statusCode()).isEqualTo(201);
        var refunded = send("POST", PATH + "/refund/estorno", null);
        assertThat(refunded.statusCode()).isEqualTo(200);
        assertRefundPreservesPayment(created, refunded);
        assertThat(json(send("GET", PATH + "/refund", null))).isEqualTo(json(refunded));
        assertProblem(send("POST", PATH + "/refund/estorno", null), 409,
                "Este pagamento já foi estornado. Não é necessário solicitar outro estorno.");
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
        assertProblem(duplicate, 409,
                "Já existe um pagamento com esse ID. Consulte a transação existente ou use outro ID para um novo pagamento.");
        assertThat(json(send("GET", PATH + "/duplicate", null))).isEqualTo(json(created));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void shouldReturnNotFoundForUnknownId() throws Exception {
        assertProblem(send("GET", PATH + "/missing", null), 404,
                "Não encontramos uma transação com esse ID. Confira o identificador e tente novamente.");
        assertProblem(send("POST", PATH + "/missing/estorno", null), 404,
                "Não encontramos uma transação com esse ID. Confira o identificador e tente novamente.");
        assertThat(repository.count()).isZero();
    }

    @Test
    void shouldRejectInvalidRequestAndMalformedJson() throws Exception {
        for (String invalid : new String[]{"{}", "{", "null", payment("invalid", "1234", "AVISTA", "2"),
                payment("invalid", "1234", "AVISTA", "1").replace("500.50", "0.00")}) {
            var response = send("POST", PATH, invalid);
            assertProblem(response, 400);
        }
        assertThat(repository.count()).isZero();
    }

    @Test
    void shouldRejectNonStringFieldsWithoutPersistingPayment() throws Exception {
        String valid = payment("001", "1234", "AVISTA", "1");
        for (String invalid : new String[]{
                valid.replace("\"001\"", "1"),
                valid.replace("\"500.50\"", "500.50"),
                valid.replace("\"parcelas\":\"1\"", "\"parcelas\":1"),
                valid.replace("\"PetShop Mundo cão\"", "true")}) {
            assertProblem(send("POST", PATH, invalid), 400);
        }
        assertThat(repository.count()).isZero();
    }

    @Test
    void shouldRejectUnknownFieldsAndAmbiguousJson() throws Exception {
        String valid = payment("001", "1234", "AVISTA", "1");
        for (String invalid : new String[]{
                valid.replace("\"valor\":", "\"status\":\"AUTORIZADO\",\"valor\":"),
                valid.replace("\"valor\":", "\"nsu\":\"1234567890\",\"valor\":"),
                valid.replace("\"valor\":", "\"codigoAutorizacao\":\"147258369\",\"valor\":"),
                valid.replace("\"valor\":", "\"valor\":\"10.00\",\"valor\":"),
                valid + "{}"}) {
            assertProblem(send("POST", PATH, invalid), 400);
        }
        assertThat(repository.count()).isZero();

        var created = send("POST", PATH, valid);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(json(created).path("transacao").path("id").asText()).isEqualTo("001");
        assertThat(repository.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"0.01,0.01", "1,1.00", "1.2,1.20", "99999999999999999.99,99999999999999999.99"})
    void shouldPreserveAmountAcrossPaymentQueryAndRefund(String amount, String expectedAmount) throws Exception {
        String body = payment("0001", "1234", "AVISTA", "1").replace("500.50", amount);
        var created = send("POST", PATH, body);
        assertThat(created.statusCode()).isEqualTo(201);
        var transaction = json(created).path("transacao");
        assertThat(transaction.path("id").asText()).isEqualTo("0001");
        assertThat(transaction.path("descricao").path("valor").asText()).isEqualTo(expectedAmount);

        var found = send("GET", PATH + "/0001", null);
        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(json(found)).isEqualTo(json(created));

        var refunded = send("POST", PATH + "/0001/estorno", null);
        assertThat(refunded.statusCode()).isEqualTo(200);
        assertRefundPreservesPayment(created, refunded);
        var saved = repository.findById("0001").orElseThrow();
        assertThat(saved.getAmount().toPlainString()).isEqualTo(expectedAmount);
        assertThat(saved.getStatus().getValue()).isEqualTo("CANCELADO");
    }

    @Test
    void shouldRejectIncompletePaymentsWithoutChangingExistingPayment() throws Exception {
        var created = send("POST", PATH, payment("original", "1234", "AVISTA", "1"));
        assertThat(created.statusCode()).isEqualTo(201);
        String valid = payment("new", "1234", "AVISTA", "1");

        for (String invalid : new String[]{
                "[]",
                "{\"transacao\":null}",
                "{\"transacao\":{}}",
                valid.replace("\"new\"", "null"),
                valid.replace("\"4444********1234\"", "null"),
                valid.replace("\"500.50\"", "null"),
                valid.replace("\"01/05/2021 18:30:00\"", "null"),
                valid.replace("\"PetShop Mundo cão\"", "null"),
                valid.replace("\"AVISTA\"", "null"),
                valid.replace("\"parcelas\":\"1\"", "\"parcelas\":null")}) {
            assertProblem(send("POST", PATH, invalid), 400);
        }

        var found = send("GET", PATH + "/original", null);
        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(json(found)).isEqualTo(json(created));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void shouldRejectUnsupportedHttpMethodAndContentType() throws Exception {
        var created = send("POST", PATH, payment("original", "1234", "AVISTA", "1"));
        assertThat(created.statusCode()).isEqualTo(201);

        var unsupported = HttpRequest.newBuilder(URI.create("http://localhost:" + port + PATH))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString(payment("new", "1234", "AVISTA", "1")))
                .build();
        var response = client.send(unsupported, HttpResponse.BodyHandlers.ofString());
        assertProblem(response, 415,
                "Envie o corpo da solicitação em JSON e use Content-Type: application/json.");
        var deletion = send("DELETE", PATH + "/original", null);
        assertProblem(deletion, 405,
                "Este endereço não aceita o método HTTP utilizado. Consulte os métodos disponíveis no cabeçalho Allow.");
        assertThat(deletion.headers().firstValue("Allow").orElseThrow()).contains("GET");

        var found = send("GET", PATH + "/original", null);
        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(json(found)).isEqualTo(json(created));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void shouldRejectUnsupportedResponseFormatBeforeChangingPayments() throws Exception {
        var created = send("POST", PATH, payment("original", "1234", "AVISTA", "1"));
        assertThat(created.statusCode()).isEqualTo(201);

        var creation = HttpRequest.newBuilder(URI.create("http://localhost:" + port + PATH))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "text/plain")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payment("new", "1234", "AVISTA", "1")))
                .build();
        var refund = HttpRequest.newBuilder(URI.create("http://localhost:" + port + PATH + "/original/estorno"))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "text/plain")
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();

        assertThat(client.send(creation, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(406);
        assertThat(client.send(refund, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(406);
        assertThat(repository.existsById("new")).isFalse();
        assertThat(repository.count()).isEqualTo(1);
        var found = send("GET", PATH + "/original", null);
        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(json(found)).isEqualTo(json(created));
    }

    @Test
    void shouldRejectMissingBodyWithoutPersistingPayment() throws Exception {
        assertProblem(send("POST", PATH, null), 400,
                "Envie os dados da transação no corpo da solicitação, em formato JSON.");
        assertThat(repository.count()).isZero();
    }

    @Test
    void shouldRejectFullCardNumberWithoutEchoingOrStoringIt() throws Exception {
        String fullCard = "4444111122221234";
        var response = send("POST", PATH, payment("full-card", "1234", "AVISTA", "1")
                .replace("4444********1234", fullCard));
        assertProblem(response, 400,
                "Informe o cartão mascarado, com quatro dígitos no início e no fim, separados por 4 a 11 asteriscos. Exemplo: 4444********1234.");
        assertThat(response.body()).doesNotContain(fullCard);
        assertThat(repository.count()).isZero();
    }

    @Test
    void shouldPreventConcurrentDuplicatePayments() throws Exception {
        var request = buildRequest("POST", PATH, payment("race", "1234", "AVISTA", "1"));
        var first = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var second = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var firstResponse = first.get(20, TimeUnit.SECONDS);
        var secondResponse = second.get(20, TimeUnit.SECONDS);
        assertThat(new int[]{firstResponse.statusCode(), secondResponse.statusCode()})
                .containsExactlyInAnyOrder(201, 409);
        var created = firstResponse.statusCode() == 201 ? firstResponse : secondResponse;
        var rejected = firstResponse.statusCode() == 409 ? firstResponse : secondResponse;
        assertProblem(rejected, 409);
        var found = send("GET", PATH + "/race", null);
        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(json(found)).isEqualTo(json(created));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void shouldPreventConcurrentRefunds() throws Exception {
        assertThat(send("POST", PATH, payment("race-refund", "1234", "AVISTA", "1")).statusCode()).isEqualTo(201);
        var request = buildRequest("POST", PATH + "/race-refund/estorno", null);
        var first = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var second = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        var firstResponse = first.get(20, TimeUnit.SECONDS);
        var secondResponse = second.get(20, TimeUnit.SECONDS);
        assertThat(new int[]{firstResponse.statusCode(), secondResponse.statusCode()})
                .containsExactlyInAnyOrder(200, 409);
        var refunded = firstResponse.statusCode() == 200 ? firstResponse : secondResponse;
        var rejected = firstResponse.statusCode() == 409 ? firstResponse : secondResponse;
        assertProblem(rejected, 409);
        var found = send("GET", PATH + "/race-refund", null);
        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(json(found)).isEqualTo(json(refunded));
        assertThat(json(found).path("transacao").path("descricao").path("status").asText())
                .isEqualTo("CANCELADO");
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void shouldExplainInvalidFieldsAndHowToCorrectThem() throws Exception {
        String valid = payment("friendly", "1234", "AVISTA", "1");
        assertProblem(send("POST", PATH, valid.replace("500.50", "0.00")), 400,
                "O valor do pagamento deve ser maior que zero.");
        assertProblem(send("POST", PATH, valid.replace("500.50", "1.234")), 400,
                "Informe um valor positivo, com até 17 dígitos inteiros e duas casas decimais, usando ponto como separador. Exemplo: 500.50.");
        assertProblem(send("POST", PATH, valid.replace("01/05/2021 18:30:00", "31/02/2021 18:30:00")), 400,
                "Informe uma data e hora válidas no formato dd/MM/aaaa HH:mm:ss. Exemplo: 01/05/2021 18:30:00.");
        assertProblem(send("POST", PATH, valid.replace("PetShop Mundo cão", "")), 400,
                "Informe o nome do estabelecimento, com até 255 caracteres.");
        assertProblem(send("POST", PATH, valid.replace("AVISTA", "OUTRO")), 400,
                "Escolha uma forma de pagamento válida: AVISTA, PARCELADO LOJA ou PARCELADO EMISSOR.");
        assertProblem(send("POST", PATH, payment("friendly", "1234", "AVISTA", "2")), 400,
                "Para pagamento à vista, informe exatamente uma parcela.");
        assertProblem(send("POST", PATH, payment("friendly", "1234", "PARCELADO LOJA", "1")), 400,
                "Para pagamento parcelado, informe pelo menos duas parcelas.");
        assertThat(repository.count()).isZero();
    }

    @Test
    void shouldExplainInvalidJsonWithoutExposingParserDetails() throws Exception {
        String valid = payment("friendly", "1234", "AVISTA", "1");
        assertProblem(send("POST", PATH, "{"), 400,
                "Não foi possível ler os dados do pagamento. Envie um único objeto JSON válido, sem campos repetidos, e informe os valores dos campos como texto entre aspas.");
        assertProblem(send("POST", PATH, valid.replace("\"500.50\"", "500.50")), 400,
                "Não foi possível ler os dados do pagamento. Envie um único objeto JSON válido, sem campos repetidos, e informe os valores dos campos como texto entre aspas.");
        assertProblem(send("POST", PATH, valid.replace("\"valor\":", "\"status\":\"AUTORIZADO\",\"valor\":")), 400,
                "A solicitação contém campos não permitidos. Envie apenas os campos de entrada do pagamento; status, NSU e código de autorização são definidos pela aplicação.");
        assertThat(repository.count()).isZero();
    }

    @Test
    void shouldExplainUnknownRoute() throws Exception {
        assertProblem(send("GET", PATH + "/missing/unknown/route", null), 404,
                "O endereço solicitado não foi encontrado. Confira a URL e tente novamente.");
    }

    private void assertRefundPreservesPayment(HttpResponse<String> created, HttpResponse<String> refunded) {
        JsonNode expected = json(created);
        var description = (ObjectNode) expected.path("transacao").path("descricao");
        assertThat(description.path("status").asText()).isEqualTo("AUTORIZADO");
        description.put("status", "CANCELADO");
        assertThat(json(refunded)).isEqualTo(expected);
    }

    private void assertProblem(HttpResponse<String> response, int status) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type").orElseThrow())
                .startsWith("application/problem+json");
        JsonNode problem = json(response);
        assertThat(problem.path("status").asInt()).isEqualTo(status);
        assertThat(problem.path("title").asText()).isEqualTo(switch (status) {
            case 400 -> "Dados inválidos";
            case 404 -> "Não encontrado";
            case 405 -> "Método não permitido";
            case 409 -> "Conflito na transação";
            case 415 -> "Formato de conteúdo não suportado";
            default -> throw new IllegalArgumentException("Status não previsto no teste: " + status);
        });
        assertThat(problem.path("detail").asText()).isNotBlank();
        assertThat(problem.has("stackTrace")).isFalse();
        assertThat(problem.has("trace")).isFalse();
    }

    private void assertProblem(HttpResponse<String> response, int status, String detail) {
        assertProblem(response, status);
        assertThat(json(response).path("detail").asText()).isEqualTo(detail);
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
