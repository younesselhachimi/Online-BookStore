package com.bookstore.client;

import com.bookstore.client.api.CatalogApi;
import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.model.*;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class CatalogLookupWritesTest extends ClientHttpFixture {
    private final String author = "{\"id\":27,\"name\":\"Same Name\",\"birthDate\":null,\"nationality\":null}";

    @ParameterizedTest @ValueSource(strings = {"createdAuthor", "reusedAuthor", "matches"})
    void sendsAuthorDetailsAndRetainsEachResolutionOutcome(String outcome) throws Exception {
        response = switch (outcome) {
            case "createdAuthor" -> "{\"createdAuthor\":" + author + ",\"reusedAuthor\":null,\"matches\":[]}";
            case "reusedAuthor" -> "{\"createdAuthor\":null,\"reusedAuthor\":" + author + ",\"matches\":[]}";
            default -> "{\"createdAuthor\":null,\"reusedAuthor\":null,\"matches\":[" + author + "]}";
        };
        var input = new AuthorInput(" Same Name ", null, null, false).asDifferentPerson();
        var result = new CatalogApi(gateway).addAuthor(input, "access-token");
        assertEquals("POST", receivedMethod);
        assertEquals("/admin/authors", receivedPath);
        assertEquals("Bearer access-token", receivedToken);
        var sent = JsonParser.parseString(receivedBody).getAsJsonObject();
        assertEquals("Same Name", sent.get("name").getAsString());
        assertTrue(sent.get("differentPerson").getAsBoolean());
        assertEquals(27, outcome.equals("matches") ? result.matches().get(0).id() : result.selectedAuthor().id());
    }

    @Test void sendsNormalizedCategoryAndPreservesConflict() throws Exception {
        response = "{\"id\":4,\"name\":\"Programming\"}";
        var api = new CatalogApi(gateway);
        assertEquals(4, api.addCategory(" Programming ", "token").id());
        assertEquals("/admin/categories", receivedPath);
        assertEquals("POST", receivedMethod);
        assertEquals("Bearer token", receivedToken);
        assertEquals("Programming", JsonParser.parseString(receivedBody).getAsJsonObject().get("name").getAsString());
        status = 409;
        response = "{\"code\":\"CONFLICT\",\"message\":\"Already exists\",\"correlationId\":\"client-test\"}";
        assertEquals(409, assertThrows(GatewayException.class, () -> api.addCategory("Programming", "token")).getStatusCode());
    }

    @ParameterizedTest @ValueSource(strings = {"null", "{}", "{\"createdAuthor\":null,\"reusedAuthor\":null,\"matches\":[]}",
            "{\"createdAuthor\":{\"id\":1,\"name\":\"A\"},\"reusedAuthor\":{\"id\":2,\"name\":\"A\"},\"matches\":[]}"})
    void rejectsEmptyOrAmbiguousAuthorResponses(String body) {
        response = body;
        assertThrows(java.io.IOException.class, () -> new CatalogApi(gateway).addAuthor(new AuthorInput("A", null, null, false), "token"));
    }

    @ParameterizedTest @ValueSource(strings = {"", " ", "\0"})
    void rejectsInvalidNamesBeforeSending(String name) {
        assertThrows(IllegalArgumentException.class, () -> new AuthorInput(name, null, null, false));
        assertThrows(IllegalArgumentException.class, () -> new CatalogApi(gateway).addCategory(name, "token"));
        assertNull(receivedPath);
    }

    @Test void rejectsMissingTokenAndFutureBirthDateBeforeSending() {
        var api = new CatalogApi(gateway);
        assertThrows(IllegalArgumentException.class, () -> api.addCategory("Books", null));
        assertThrows(IllegalArgumentException.class, () -> api.addAuthor(new AuthorInput("A", null, null, false), " "));
        assertThrows(IllegalArgumentException.class, () -> new AuthorInput("A", "2999-01-01", null, false));
        assertNull(receivedPath);
    }
}
