package com.bookstore.order.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.bookstore.order.exception.ServiceUnavailableException;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

class HttpCatalogClientTest {
    @RegisterExtension
    static WireMockExtension catalog = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort()).build();

    private final HttpCatalogClient client = new HttpCatalogClient(
            HttpClient.newHttpClient(), catalog.baseUrl(), Duration.ofMillis(300));

    @Test
    void foundBookIsMapped() {
        catalog.stubFor(get("/books/7").willReturn(okJson("""
                {"id":7,"title":"Dune","authorId":1,"authorName":"Frank Herbert",
                 "categoryId":2,"categoryName":"Science fiction","priceInCentimes":1250,
                 "coverReference":"dune.jpg"}
                """)));

        Optional<CatalogBook> book = client.findBook(7);

        assertEquals(Optional.of(new CatalogBook(7, "Dune", 1250)), book);
    }

    @Test
    void missingBookIsEmpty() {
        catalog.stubFor(get("/books/8").willReturn(aResponse().withStatus(404)
                .withBody("{\"code\":\"BOOK_NOT_FOUND\"}")));

        assertTrue(client.findBook(8).isEmpty());
    }

    @Test
    void serverErrorIsUnavailable() {
        catalog.stubFor(get("/books/7").willReturn(aResponse().withStatus(503)));

        assertThrows(ServiceUnavailableException.class, () -> client.findBook(7));
    }

    @Test
    void slowCatalogIsUnavailable() {
        catalog.stubFor(get("/books/7").willReturn(okJson("{}").withFixedDelay(1000)));

        assertThrows(ServiceUnavailableException.class, () -> client.findBook(7));
    }

    @Test
    void brokenConnectionIsUnavailable() {
        catalog.stubFor(get("/books/7").willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        assertThrows(ServiceUnavailableException.class, () -> client.findBook(7));
    }
}
