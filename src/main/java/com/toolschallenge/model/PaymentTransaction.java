package com.toolschallenge.model;

import com.toolschallenge.exception.PaymentException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payment_transactions")
public class PaymentTransaction {

    @Id
    private String id;

    @Column(nullable = false)
    private String card;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private LocalDateTime dateTime;

    @Column(nullable = false)
    private String merchant;

    @Column(nullable = false)
    private String nsu;

    private String authorizationCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentType paymentType;

    @Column(nullable = false)
    private int installments;

    @Version
    private Long version;

    protected PaymentTransaction() {
    }

    public PaymentTransaction(String id, String card, BigDecimal amount,
                              LocalDateTime dateTime, String merchant, String nsu,
                              String authorizationCode, PaymentStatus status,
                              PaymentType paymentType, int installments) {
        this.id = id;
        this.card = card;
        this.amount = amount;
        this.dateTime = dateTime;
        this.merchant = merchant;
        this.nsu = nsu;
        this.authorizationCode = authorizationCode;
        this.status = status;
        this.paymentType = paymentType;
        this.installments = installments;
    }

    public void cancel() {
        if (status == PaymentStatus.CANCELED) {
            throw PaymentException.conflict("Este pagamento já foi estornado. Não é necessário solicitar outro estorno.");
        }
        if (status != PaymentStatus.AUTHORIZED) {
            throw PaymentException.conflict("Este pagamento não foi autorizado e, por isso, não pode ser estornado.");
        }
        status = PaymentStatus.CANCELED;
    }

    public String getId() {
        return id;
    }

    public String getCard() {
        return card;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDateTime getDateTime() {
        return dateTime;
    }

    public String getMerchant() {
        return merchant;
    }

    public String getNsu() {
        return nsu;
    }

    public String getAuthorizationCode() {
        return authorizationCode;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public PaymentType getPaymentType() {
        return paymentType;
    }

    public int getInstallments() {
        return installments;
    }
}
