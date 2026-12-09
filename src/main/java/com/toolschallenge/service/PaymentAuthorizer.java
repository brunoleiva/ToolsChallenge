package com.toolschallenge.service;

import com.toolschallenge.model.PaymentStatus;
import org.springframework.stereotype.Component;

@Component
public class PaymentAuthorizer {

    public PaymentStatus authorize(String maskedCard) {
        return maskedCard.endsWith("0000") ? PaymentStatus.DENIED : PaymentStatus.AUTHORIZED;
    }
}
