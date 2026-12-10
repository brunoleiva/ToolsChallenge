package com.toolschallenge.service;

import com.toolschallenge.dto.PaymentDescriptionResponse;
import com.toolschallenge.dto.PaymentMethodDto;
import com.toolschallenge.dto.PaymentRequest;
import com.toolschallenge.dto.PaymentResponse;
import com.toolschallenge.dto.PaymentTransactionResponse;
import com.toolschallenge.exception.PaymentException;
import com.toolschallenge.model.PaymentStatus;
import com.toolschallenge.model.PaymentTransaction;
import com.toolschallenge.repository.PaymentTransactionRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;

@Service
public class PaymentService {

    private final PaymentTransactionRepository repository;
    private final PaymentAuthorizer authorizer;
    private final SecureRandom random = new SecureRandom();

    public PaymentService(PaymentTransactionRepository repository, PaymentAuthorizer authorizer) {
        this.repository = repository;
        this.authorizer = authorizer;
    }

    @Transactional
    public PaymentResponse pay(PaymentRequest request) {
        PaymentInput input = PaymentInput.from(request);
        if (repository.existsById(input.id())) {
            throw PaymentException.conflict("Já existe um pagamento com esse ID. Consulte a transação existente ou use outro ID para um novo pagamento.");
        }

        PaymentStatus status = authorizer.authorize(input.card());
        String nsu = String.format(Locale.ROOT, "%010d", random.nextLong(10_000_000_000L));
        String authorizationCode = status == PaymentStatus.AUTHORIZED
                ? String.format(Locale.ROOT, "%09d", random.nextInt(1_000_000_000)) : null;
        PaymentTransaction payment = new PaymentTransaction(
                input.id(),
                input.card(),
                input.amount(),
                input.dateTime(),
                input.merchant(),
                nsu,
                authorizationCode,
                status,
                input.paymentType(),
                input.installments());

        return toResponse(repository.saveAndFlush(payment));
    }

    @Transactional(readOnly = true)
    public PaymentResponse findById(String id) {
        return toResponse(findPayment(id));
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> findAll() {
        return repository.findAll(Sort.by("id")).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public PaymentResponse refund(String id) {
        PaymentTransaction payment = findPayment(id);
        payment.cancel();
        repository.flush();
        return toResponse(payment);
    }

    private PaymentTransaction findPayment(String id) {
        return repository.findById(id).orElseThrow(PaymentException::notFound);
    }

    private PaymentResponse toResponse(PaymentTransaction payment) {
        var description = new PaymentDescriptionResponse(
                payment.getAmount().toPlainString(),
                payment.getDateTime().format(PaymentInput.DATE_FORMAT),
                payment.getMerchant(),
                payment.getNsu(),
                payment.getAuthorizationCode(),
                payment.getStatus().getValue());
        var paymentMethod = new PaymentMethodDto(
                payment.getPaymentType().getValue(),
                Integer.toString(payment.getInstallments()));
        var transaction = new PaymentTransactionResponse(
                payment.getCard(), payment.getId(), description, paymentMethod);

        return new PaymentResponse(transaction);
    }
}
