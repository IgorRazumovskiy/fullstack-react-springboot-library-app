package com.luv2code.springbootlibrary.service;

import com.luv2code.springbootlibrary.dao.PaymentRepository;
import com.luv2code.springbootlibrary.entity.Payment;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.net.RequestOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.Map;

@Service
// StripeException is checked, so it wouldn't roll back by default
@Transactional(rollbackFor = StripeException.class)
public class PaymentService {

    static final String CURRENCY = "usd";
    static final String USER_EMAIL = "user_email";
    static final String FEES_CLEARED = "fees_cleared";

    private final PaymentRepository paymentRepository;
    private final RequestOptions stripeRequestOptions;

    public PaymentService(
            PaymentRepository paymentRepository,
            @Value("${stripe.key.secret}") String secretKey) {
        this.paymentRepository = paymentRepository;
        this.stripeRequestOptions = RequestOptions.builder().setApiKey(secretKey).build();
    }

    /** Creates a PaymentIntent for the user's outstanding fees. The amount always comes from the database. */
    public PaymentIntent createPaymentIntent(String userEmail) throws StripeException {
        Payment payment = requirePayment(paymentRepository.findByUserEmail(userEmail));
        long amount = toCents(payment.getAmount());
        if (amount <= 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No outstanding fees");
        }

        Map<String, Object> params = new HashMap<>();
        params.put("amount", amount);
        params.put("currency", CURRENCY);
        params.put("metadata", Map.of(USER_EMAIL, payment.getUserEmail()));
        // Stripe no longer accepts "payment_method_types"; methods are managed in the Stripe Dashboard.
        // allow_redirects=never keeps the card-only confirmCardPayment flow working without a return_url.
        params.put("automatic_payment_methods", Map.of("enabled", true, "allow_redirects", "never"));
        return PaymentIntent.create(params, stripeRequestOptions);
    }

    /**
     * Verifies the payment with Stripe and deducts the paid amount from the user's fees. Deducting, rather than
     * resetting to 0, keeps any fee added after the PaymentIntent was created.
     *
     * @return the fees still outstanding
     */
    public double completePayment(String userEmail, String paymentIntentId) throws StripeException {
        Payment payment = requirePayment(paymentRepository.findWithLockByUserEmail(userEmail));
        PaymentIntent paymentIntent = retrievePaymentIntent(paymentIntentId);
        Map<String, String> metadata = paymentIntent.getMetadata();

        if (metadata == null || !payment.getUserEmail().equals(metadata.get(USER_EMAIL))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Payment belongs to another user");
        }
        if (!"succeeded".equals(paymentIntent.getStatus()) || !CURRENCY.equals(paymentIntent.getCurrency())) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "Payment has not succeeded");
        }
        if (metadata.containsKey(FEES_CLEARED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment has already been used");
        }

        long remaining = Math.max(0, toCents(payment.getAmount()) - paymentIntent.getAmountReceived());
        payment.setAmount(remaining / 100.0);
        paymentRepository.saveAndFlush(payment);

        // Last step: if Stripe fails here, the fees are rolled back and the request can be retried
        paymentIntent.update(Map.of("metadata", Map.of(FEES_CLEARED, "true")), stripeRequestOptions);
        return payment.getAmount();
    }

    private PaymentIntent retrievePaymentIntent(String paymentIntentId) throws StripeException {
        if (!paymentIntentId.startsWith("pi_")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment ID");
        }
        try {
            return PaymentIntent.retrieve(paymentIntentId, stripeRequestOptions);
        } catch (InvalidRequestException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment ID", e);
        }
    }

    private static Payment requirePayment(Payment payment) {
        if (payment == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment information is missing");
        }
        return payment;
    }

    private static long toCents(double amount) {
        return Math.round(amount * 100);
    }
}
