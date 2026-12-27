package com.luv2code.springbootlibrary.service;

import com.luv2code.springbootlibrary.dao.PaymentRepository;
import com.luv2code.springbootlibrary.entity.Payment;
import com.stripe.exception.InvalidRequestException;
import com.stripe.model.PaymentIntent;
import com.stripe.net.RequestOptions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTests {

    private static final String EMAIL = "user@example.com";
    private static final String ID = "pi_123";

    private final PaymentRepository repository = mock(PaymentRepository.class);
    private final PaymentService service = new PaymentService(repository, "sk_test_dummy");
    private final Payment payment = new Payment();
    private MockedStatic<PaymentIntent> stripe;

    @BeforeEach
    void setUp() {
        payment.setUserEmail(EMAIL);
        payment.setAmount(5.0);
        when(repository.findByUserEmail(EMAIL)).thenReturn(payment);
        when(repository.findWithLockByUserEmail(EMAIL)).thenReturn(payment);
        stripe = mockStatic(PaymentIntent.class);
    }

    @AfterEach
    void tearDown() {
        stripe.close();
    }

    @Test
    void intentUsesAmountAndEmailFromDatabase() throws Exception {
        service.createPaymentIntent(EMAIL);

        stripe.verify(() -> PaymentIntent.create(argThat((Map<String, Object> params) ->
                params.get("amount").equals(500L) && params.get("currency").equals("usd")
                        && params.get("metadata").equals(Map.of("user_email", EMAIL))), any(RequestOptions.class)));
    }

    @Test
    void noIntentWithoutFees() {
        payment.setAmount(0);
        assertStatus(HttpStatus.CONFLICT, () -> service.createPaymentIntent(EMAIL));
        stripe.verifyNoInteractions();
    }

    @Test
    void succeededPaymentClearsFeesAndIsMarkedAsUsed() throws Exception {
        PaymentIntent intent = intent("succeeded", 500L, Map.of("user_email", EMAIL));

        assertEquals(0.0, service.completePayment(EMAIL, ID));

        assertEquals(0.0, payment.getAmount());
        verify(repository).saveAndFlush(payment);
        verify(intent).update(eq(Map.<String, Object>of("metadata", Map.of("fees_cleared", "true"))),
                any(RequestOptions.class));
    }

    @Test
    void feeAddedDuringPaymentIsKept() throws Exception {
        intent("succeeded", 300L, Map.of("user_email", EMAIL));
        assertEquals(2.0, service.completePayment(EMAIL, ID));
    }

    @Test
    void unpaidIntentIsRejected() throws Exception {
        intent("requires_payment_method", 0L, Map.of("user_email", EMAIL));
        assertFeesKept(HttpStatus.PAYMENT_REQUIRED, ID);
    }

    @Test
    void wrongCurrencyIsRejected() throws Exception {
        PaymentIntent intent = intent("succeeded", 500L, Map.of("user_email", EMAIL));
        when(intent.getCurrency()).thenReturn("jpy");
        assertFeesKept(HttpStatus.PAYMENT_REQUIRED, ID);
    }

    @Test
    void anotherUsersPaymentIsRejected() throws Exception {
        intent("succeeded", 500L, Map.of("user_email", "other@example.com"));
        assertFeesKept(HttpStatus.FORBIDDEN, ID);
    }

    @Test
    void reusedPaymentIsRejected() throws Exception {
        intent("succeeded", 500L, Map.of("user_email", EMAIL, "fees_cleared", "true"));
        assertFeesKept(HttpStatus.CONFLICT, ID);
    }

    @Test
    void unknownPaymentIsRejected() {
        stripe.when(() -> PaymentIntent.retrieve(anyString(), any(RequestOptions.class)))
                .thenThrow(mock(InvalidRequestException.class));
        assertFeesKept(HttpStatus.BAD_REQUEST, ID);
        assertFeesKept(HttpStatus.BAD_REQUEST, "");
    }

    private PaymentIntent intent(String status, long received, Map<String, String> metadata) {
        PaymentIntent intent = mock(PaymentIntent.class);
        when(intent.getStatus()).thenReturn(status);
        when(intent.getCurrency()).thenReturn("usd");
        when(intent.getAmountReceived()).thenReturn(received);
        when(intent.getMetadata()).thenReturn(metadata);
        stripe.when(() -> PaymentIntent.retrieve(eq(ID), any(RequestOptions.class))).thenReturn(intent);
        return intent;
    }

    private void assertFeesKept(HttpStatus expected, String paymentIntentId) {
        assertStatus(expected, () -> service.completePayment(EMAIL, paymentIntentId));
        assertEquals(5.0, payment.getAmount());
        verify(repository, never()).saveAndFlush(any());
    }

    private static void assertStatus(HttpStatus expected, org.junit.jupiter.api.function.Executable call) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, call).getStatusCode());
    }
}
