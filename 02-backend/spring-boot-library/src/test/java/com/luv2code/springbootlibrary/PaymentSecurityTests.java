package com.luv2code.springbootlibrary;

import com.luv2code.springbootlibrary.service.PaymentService;
import com.stripe.model.PaymentIntent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentSecurityTests {

    private static final String PAYMENT_INTENT = "/api/payment/secure/payment-intent";
    private static final String PAYMENT_COMPLETE = "/api/payment/secure/payment-complete";
    private static final String BODY = "{\"amount\":100,\"currency\":\"USD\",\"receiptEmail\":\"user@example.com\"}";
    private static final String VALID_TOKEN = token("valid-signature");
    private static final String FORGED_TOKEN = token("forged-signature");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private PaymentService paymentService;

    @BeforeEach
    void setUp() throws Exception {
        when(jwtDecoder.decode(anyString())).thenThrow(new BadJwtException("Invalid signature"));
        doReturn(Jwt.withTokenValue(VALID_TOKEN)
                .header("alg", "RS256").subject("user").build()).when(jwtDecoder).decode(VALID_TOKEN);
        when(paymentService.createPaymentIntent(any())).thenReturn(new PaymentIntent());
    }

    @Test
    void paymentIntentWithoutTokenIsRejected() throws Exception {
        mockMvc.perform(post(PAYMENT_INTENT).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(paymentService);
    }

    @Test
    void paymentCompleteWithoutTokenIsRejected() throws Exception {
        mockMvc.perform(put(PAYMENT_COMPLETE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(paymentService);
    }

    @Test
    void paymentCompleteWithForgedTokenIsRejected() throws Exception {
        mockMvc.perform(put(PAYMENT_COMPLETE).header(HttpHeaders.AUTHORIZATION, "Bearer " + FORGED_TOKEN))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(paymentService);
    }

    // Without the "Bearer " prefix Spring Security ignores the token, but ExtractJWT would still decode it
    @Test
    void paymentCompleteWithForgedTokenWithoutBearerPrefixIsRejected() throws Exception {
        mockMvc.perform(put(PAYMENT_COMPLETE).header(HttpHeaders.AUTHORIZATION, FORGED_TOKEN))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(paymentService);
    }

    @Test
    void loggedInUserCanPay() throws Exception {
        mockMvc.perform(post(PAYMENT_INTENT).header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());
        mockMvc.perform(put(PAYMENT_COMPLETE).header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN))
                .andExpect(status().isOk());
        verify(paymentService).stripePayment("user@example.com");
    }

    private static String token(String signature) {
        return base64("{\"alg\":\"RS256\"}") + "." + base64("{\"email\":\"user@example.com\"}") + "."
                + base64(signature);
    }

    private static String base64(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
