package com.toolschallenge.controller;

import com.toolschallenge.dto.PaymentRequest;
import com.toolschallenge.dto.PaymentResponse;
import com.toolschallenge.service.PaymentService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping(value = "/api/v1/pagamentos", produces = MediaType.APPLICATION_JSON_VALUE)
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> pay(@RequestBody PaymentRequest request) {
        PaymentResponse response = service.pay(request);
        var location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .pathSegment(response.transacao().id())
                .build()
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public List<PaymentResponse> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public PaymentResponse findById(@PathVariable("id") String id) {
        return service.findById(id);
    }

    @PostMapping("/{id}/estorno")
    public PaymentResponse refund(@PathVariable("id") String id) {
        return service.refund(id);
    }
}
