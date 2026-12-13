package com.bookstore.order.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.bookstore.order.exception.ServiceUnavailableException;
import com.bookstore.order.model.OrderLine;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

class HttpInventoryClientTest {
    private static final String RESERVATIONS = "/internal/reservations";

    @RegisterExtension
    static WireMockExtension inventory = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort()).build();

    private final HttpInventoryClient client = new HttpInventoryClient(
            HttpClient.newHttpClient(), inventory.baseUrl(), Duration.ofMillis(300));

    private final List<OrderLine> lines = List.of(
            new OrderLine(7, "Dune", 1250, 2),
            new OrderLine(9, "Emma", 800, 1));

    @Test
    void reserveSendsOrderIdAndItems() {
        inventory.stubFor(post(RESERVATIONS).willReturn(okJson("{\"orderId\":5,\"status\":\"HELD\"}")));

        ReservationStatus status = client.reserve(5, lines);

        assertEquals(ReservationStatus.RESERVED, status);
        inventory.verify(postRequestedFor(urlEqualTo(RESERVATIONS)).withRequestBody(equalToJson("""
                {"orderId":5,"items":[{"bookId":7,"quantity":2},{"bookId":9,"quantity":1}]}
                """)));
    }

    @ParameterizedTest
    @CsvSource({"409, OUT_OF_STOCK", "404, STOCK_NOT_FOUND"})
    void stockProblemsAreOutOfStock(int status, String code) {
        inventory.stubFor(post(RESERVATIONS).willReturn(error(status, code)));

        assertEquals(ReservationStatus.OUT_OF_STOCK, client.reserve(5, lines));
    }

    @ParameterizedTest
    @CsvSource({"409, DUPLICATE_ID", "409, CONFLICT", "400, INVALID_INPUT", "503, SERVICE_UNAVAILABLE"})
    void otherReserveErrorsAreUnavailable(int status, String code) {
        inventory.stubFor(post(RESERVATIONS).willReturn(error(status, code)));

        assertThrows(ServiceUnavailableException.class, () -> client.reserve(5, lines));
    }

    @Test
    void slowReserveIsUnavailable() {
        inventory.stubFor(post(RESERVATIONS).willReturn(okJson("{}").withFixedDelay(1000)));

        assertThrows(ServiceUnavailableException.class, () -> client.reserve(5, lines));
    }

    @Test
    void confirmCallsConfirmRoute() {
        inventory.stubFor(put(RESERVATIONS + "/5/confirm")
                .willReturn(okJson("{\"orderId\":5,\"status\":\"CONFIRMED\"}")));

        client.confirm(5);

        inventory.verify(putRequestedFor(urlEqualTo(RESERVATIONS + "/5/confirm")));
    }

    @Test
    void releaseCallsReleaseRoute() {
        inventory.stubFor(put(RESERVATIONS + "/5/release")
                .willReturn(okJson("{\"orderId\":5,\"status\":\"RELEASED\"}")));

        client.release(5);

        inventory.verify(putRequestedFor(urlEqualTo(RESERVATIONS + "/5/release")));
    }

    @Test
    void confirmErrorIsUnavailable() {
        inventory.stubFor(put(RESERVATIONS + "/5/confirm").willReturn(error(404, "RESERVATION_NOT_FOUND")));

        assertThrows(ServiceUnavailableException.class, () -> client.confirm(5));
    }

    @Test
    void releaseErrorIsUnavailable() {
        inventory.stubFor(put(RESERVATIONS + "/5/release").willReturn(error(503, "SERVICE_UNAVAILABLE")));

        assertThrows(ServiceUnavailableException.class, () -> client.release(5));
    }

    private static ResponseDefinitionBuilder error(int status, String code) {
        return aResponse().withStatus(status).withHeader("Content-Type", "application/json")
                .withBody("{\"code\":\"" + code + "\",\"message\":\"test\",\"correlationId\":\"c-1\"}");
    }
}
