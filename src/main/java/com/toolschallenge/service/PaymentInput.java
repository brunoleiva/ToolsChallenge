package com.toolschallenge.service;

import com.toolschallenge.dto.PaymentRequest;
import com.toolschallenge.exception.PaymentException;
import com.toolschallenge.model.PaymentType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;

record PaymentInput(String id, String card, BigDecimal amount, LocalDateTime dateTime,
                    String merchant, PaymentType paymentType, int installments) {

    static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter
            .ofPattern("dd/MM/uuuu HH:mm:ss", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);

    static PaymentInput from(PaymentRequest request) {
        if (request == null || request.transacao() == null) {
            throw PaymentException.invalid("Informe os dados da transação no campo transacao.");
        }
        var transaction = request.transacao();
        var description = transaction.descricao();
        var paymentMethod = transaction.formaPagamento();
        if (description == null) {
            throw PaymentException.invalid("Informe os dados da compra no campo descricao.");
        }
        if (paymentMethod == null) {
            throw PaymentException.invalid("Informe a forma de pagamento no campo formaPagamento.");
        }
        if (transaction.id() == null || transaction.id().isBlank()) {
            throw PaymentException.invalid("Informe o ID da transação.");
        }
        if (!transaction.id().matches("[A-Za-z0-9_-]{1,255}")) {
            throw PaymentException.invalid("Informe um ID de 1 a 255 caracteres, usando apenas letras sem acentos, números, hífens ou sublinhados.");
        }
        if (transaction.cartao() == null || transaction.cartao().isBlank()) {
            throw PaymentException.invalid("Informe o cartão mascarado.");
        }
        if (!transaction.cartao().matches("[0-9]{4}\\*{4,11}[0-9]{4}")) {
            throw PaymentException.invalid("Informe o cartão mascarado, com quatro dígitos no início e no fim, separados por 4 a 11 asteriscos. Exemplo: 4444********1234.");
        }
        if (description.estabelecimento() == null || description.estabelecimento().isBlank()
                || description.estabelecimento().length() > 255) {
            throw PaymentException.invalid("Informe o nome do estabelecimento, com até 255 caracteres.");
        }

        var paymentType = PaymentType.fromValue(paymentMethod.tipo())
                .orElseThrow(() -> PaymentException.invalid("Escolha uma forma de pagamento válida: AVISTA, PARCELADO LOJA ou PARCELADO EMISSOR."));
        int installments = parseInstallments(paymentMethod.parcelas(), paymentType);
        BigDecimal amount = parseAmount(description.valor());
        LocalDateTime dateTime = parseDate(description.dataHora());

        return new PaymentInput(transaction.id(), transaction.cartao(), amount,
                dateTime, description.estabelecimento(), paymentType, installments);
    }

    private static BigDecimal parseAmount(String value) {
        if (value == null || value.isBlank()) {
            throw PaymentException.invalid("Informe o valor do pagamento.");
        }
        if (!value.matches("[0-9]{1,17}(\\.[0-9]{1,2})?")) {
            throw PaymentException.invalid("Informe um valor positivo, com até 17 dígitos inteiros e duas casas decimais, usando ponto como separador. Exemplo: 500.50.");
        }
        BigDecimal amount = new BigDecimal(value);
        if (amount.signum() <= 0) {
            throw PaymentException.invalid("O valor do pagamento deve ser maior que zero.");
        }
        return amount.setScale(2);
    }

    private static LocalDateTime parseDate(String value) {
        if (value == null || value.isBlank()) {
            throw PaymentException.invalid("Informe a data e a hora da compra no campo dataHora.");
        }
        String invalidDateMessage = "Informe uma data e hora válidas no formato dd/MM/aaaa HH:mm:ss. Exemplo: 01/05/2021 18:30:00.";
        if (value.length() != 19) {
            throw PaymentException.invalid(invalidDateMessage);
        }
        try {
            LocalDateTime dateTime = LocalDateTime.parse(value, DATE_FORMAT);
            if (dateTime.getYear() < 1) {
                throw PaymentException.invalid("Informe uma data com ano entre 0001 e 9999.");
            }
            return dateTime;
        } catch (DateTimeParseException exception) {
            throw PaymentException.invalid(invalidDateMessage);
        }
    }

    private static int parseInstallments(String value, PaymentType type) {
        if (value == null || value.isBlank()) {
            throw PaymentException.invalid("Informe a quantidade de parcelas.");
        }
        if (!value.matches("[0-9]+")) {
            throw PaymentException.invalid("Informe a quantidade de parcelas como um número inteiro positivo.");
        }

        int installments;
        try {
            installments = Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw PaymentException.invalid("A quantidade de parcelas ultrapassa o limite permitido. Informe uma quantidade menor.");
        }
        if (installments == 0) {
            throw PaymentException.invalid("A quantidade de parcelas deve ser maior que zero.");
        }
        if (type == PaymentType.CASH && installments != 1) {
            throw PaymentException.invalid("Para pagamento à vista, informe exatamente uma parcela.");
        }
        if (type != PaymentType.CASH && installments < 2) {
            throw PaymentException.invalid("Para pagamento parcelado, informe pelo menos duas parcelas.");
        }
        return installments;
    }
}
