package pe.ralvaro.hotelyaback.controller.advice;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class ApiErrorsTests {
    private final ApiErrors advice = new ApiErrors();

    @Test void unexpectedFailuresKeepTheFieldErrorContractWithoutInternalDetails() {
        var response = advice.unexpected(new IllegalStateException("internal diagnostic"));
        assertEquals(500, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().fields().isEmpty());
        assertFalse(response.getBody().message().contains("internal diagnostic"));
    }

    @Test void frameworkErrorsKeepTheirHttpStatusAndHideTheirReason() {
        var response = advice.unexpected(new ResponseStatusException(HttpStatus.NOT_FOUND, "internal resource path"));
        assertEquals(404, response.getStatusCode().value());
        assertEquals("Recurso no encontrado.", response.getBody().message());
        assertTrue(response.getBody().fields().isEmpty());
    }
}
