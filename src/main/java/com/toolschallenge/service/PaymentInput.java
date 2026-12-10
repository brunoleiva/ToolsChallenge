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
            throw PaymentException.invalid("transacao é obrigatória.");
        }
        var transaction = request.transacao();
        var description = transaction.descricao();
        var paymentMethod = transaction.formaPagamento();
        if (description == null) {
            throw PaymentException.invalid("descricao é obrigatória.");
        }
        if (paymentMethod == null) {
            throw PaymentException.invalid("formaPagamento é obrigatória.");
        }
        if (transaction.id() == null || !transaction.id().matches("[A-Za-z0-9_-]{1,255}")) {
            throw PaymentException.invalid("id deve conter de 1 a 255 letras, números, hífens ou sublinhados.");
        }
        if (transaction.cartao() == null || !transaction.cartao().matches("[0-9]{4}\\*{4,11}[0-9]{4}")) {
            throw PaymentException.invalid("cartao deve estar mascarado.");
        }
        if (description.estabelecimento() == null || description.estabelecimento().isBlank()
                || description.estabelecimento().length() > 255) {
            throw PaymentException.invalid("estabelecimento deve ter de 1 a 255 caracteres.");
        }

        var paymentType = PaymentType.fromValue(paymentMethod.tipo())
                .orElseThrow(() -> PaymentException.invalid("tipo de pagamento inválido."));
        int installments = parseInstallments(paymentMethod.parcelas(), paymentType);
        BigDecimal amount = parseAmount(description.valor());
        LocalDateTime dateTime = parseDate(description.dataHora());

        return new PaymentInput(transaction.id(), transaction.cartao(), amount,
                dateTime, description.estabelecimento(), paymentType, installments);
    }

    private static BigDecimal parseAmount(String value) {
        if (value == null || !value.matches("[0-9]{1,17}(\\.[0-9]{1,2})?")) {
            throw PaymentException.invalid("valor deve ser decimal, com até duas casas decimais.");
        }
        BigDecimal amount = new BigDecimal(value);
        if (amount.signum() <= 0) {
            throw PaymentException.invalid("valor deve ser maior que zero.");
        }
        return amount.setScale(2);
    }

    private static LocalDateTime parseDate(String value) {
        if (value == null) {
            throw PaymentException.invalid("dataHora é obrigatória.");
        }
        if (value.length() != 19) {
            throw PaymentException.invalid("dataHora deve ser uma data válida no formato dd/MM/aaaa HH:mm:ss.");
        }
        try {
            LocalDateTime dateTime = LocalDateTime.parse(value, DATE_FORMAT);
            if (dateTime.getYear() < 1) {
                throw PaymentException.invalid("dataHora deve ter um ano entre 0001 e 9999.");
            }
            return dateTime;
        } catch (DateTimeParseException exception) {
            throw PaymentException.invalid("dataHora deve ser uma data válida no formato dd/MM/aaaa HH:mm:ss.");
        }
    }

    private static int parseInstallments(String value, PaymentType type) {
        if (value == null || !value.matches("[0-9]+")) {
            throw PaymentException.invalid("parcelas deve ser um número inteiro positivo.");
        }

        int installments;
        try {
            installments = Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw PaymentException.invalid("parcelas deve ser um número inteiro positivo.");
        }
        if (type == PaymentType.CASH && installments != 1) {
            throw PaymentException.invalid("Pagamento à vista exige uma parcela.");
        }
        if (type != PaymentType.CASH && installments < 2) {
            throw PaymentException.invalid("Pagamento parcelado exige pelo menos duas parcelas.");
        }
        return installments;
    }
}
