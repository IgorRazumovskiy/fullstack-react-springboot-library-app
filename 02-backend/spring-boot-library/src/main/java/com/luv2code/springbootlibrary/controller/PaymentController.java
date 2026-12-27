package com.luv2code.springbootlibrary.controller;

import com.luv2code.springbootlibrary.service.PaymentService;
import com.luv2code.springbootlibrary.utils.ExtractJWT;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@CrossOrigin("https://localhost:3000")
@RestController
@RequestMapping("/api/payment/secure")
public class PaymentController {

    private static final String EMAIL = "\"email\"";
    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/payment-intent")
    public ResponseEntity<String> createPaymentIntent(@RequestHeader(HttpHeaders.AUTHORIZATION) String token)
            throws StripeException {
        String userEmail = ExtractJWT.payloadJWTExtraction(token, EMAIL);
        PaymentIntent paymentIntent = paymentService.createPaymentIntent(userEmail);
        return ResponseEntity.ok(paymentIntent.toJson());
    }

    /** Returns the fees still outstanding after the payment. */
    @PutMapping("/payment-complete")
    public ResponseEntity<Double> completePayment(@RequestHeader(HttpHeaders.AUTHORIZATION) String token,
                                                  @RequestParam String paymentIntentId) throws StripeException {
        String userEmail = ExtractJWT.payloadJWTExtraction(token, EMAIL);
        return ResponseEntity.ok(paymentService.completePayment(userEmail, paymentIntentId));
    }
}
