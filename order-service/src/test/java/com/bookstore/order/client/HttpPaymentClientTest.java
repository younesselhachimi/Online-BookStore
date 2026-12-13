package com.bookstore.order.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.http.HttpClient;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.bookstore.order.exception.ServiceUnavailableException;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

class HttpPaymentClientTest {
    private static final String PAYMENTS = "/internal/payments";

    @RegisterExtension
    static WireMockExtension payment = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort()).build();

    private final HttpPaymentClient client = new HttpPaymentClient(
            HttpClient.newHttpClient(), payment.baseUrl(), Duration.ofMillis(300));

    @Test
    void approvedPaymentHasReference() {
        payment.stubFor(post(PAYMENTS).willReturn(okJson(
                "{\"orderId\":5,\"status\":\"APPROVED\",\"reference\":\"PAY-5\"}")));

        PaymentResult result = client.pay(5, 2500);

        assertEquals(PaymentResult.approved("PAY-5"), result);
        payment.verify(postRequestedFor(urlEqualTo(PAYMENTS))
                .withRequestBody(equalToJson("{\"orderId\":5,\"amountInCentimes\":2500}")));
    }

    @Test
    void refusedPaymentIsRefused() {
        payment.stubFor(post(PAYMENTS).willReturn(okJson("{\"orderId\":5,\"status\":\"REFUSED\"}")));

        assertEquals(PaymentResult.refused(), client.pay(5, 2500));
    }

    @Test
    void serverErrorIsUnavailable() {
        payment.stubFor(post(PAYMENTS).willReturn(aResponse().withStatus(500)));

        assertThrows(ServiceUnavailableException.class, () -> client.pay(5, 2500));
    }

    @Test
    void unreadableAnswerIsUnavailable() {
        payment.stubFor(post(PAYMENTS).willReturn(okJson("{\"orderId\":5,\"status\":\"MAYBE\"}")));

        assertThrows(ServiceUnavailableException.class, () -> client.pay(5, 2500));
    }

    @Test
    void slowPaymentIsUnavailable() {
        payment.stubFor(post(PAYMENTS).willReturn(okJson("{}").withFixedDelay(1000)));

        assertThrows(ServiceUnavailableException.class, () -> client.pay(5, 2500));
    }

    @Test
    void brokenConnectionIsUnavailable() {
        payment.stubFor(post(PAYMENTS).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        assertThrows(ServiceUnavailableException.class, () -> client.pay(5, 2500));
    }
}
