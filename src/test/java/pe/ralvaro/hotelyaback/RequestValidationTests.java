package pe.ralvaro.hotelyaback;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import pe.ralvaro.hotelyaback.dto.request.*;
import pe.ralvaro.hotelyaback.model.RateMode;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RequestValidationTests {
    @Test void nestedRateErrorsIdentifyTheirArrayPosition() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            var room = new RoomWrite("Suite", "Descripción", 0, 3, 1, null, List.of(), List.of(),
                    List.of(new RoomRateWrite(RateMode.HOUR, new BigDecimal("0.001"), null, null)));
            var errors = factory.getValidator().validate(room);
            assertTrue(errors.stream().anyMatch(e -> e.getPropertyPath().toString().equals("rates[0].amount")));
        }
    }
    @Test void normalizationPrecedesLengthValidation() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            var room = new RoomWrite(" " + "a".repeat(200) + " ", "Descripción", 0, 3, 1, null, List.of(), List.of(), List.of());
            assertTrue(factory.getValidator().validate(room).isEmpty());
            assertEquals(200, room.name().length());
        }
    }
    @Test void malformedEmailAndMissingPasswordAreRejected() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            var errors = factory.getValidator().validate(new AuthCredentialsRequest("a@b", null));
            assertTrue(errors.stream().anyMatch(e -> e.getPropertyPath().toString().equals("email")));
            assertTrue(errors.stream().anyMatch(e -> e.getPropertyPath().toString().equals("password")));
        }
    }
    @Test void loginDoesNotApplyRegistrationPasswordLength() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().validate(new AuthCredentialsRequest(" a@b.com ", "x")).isEmpty());
        }
    }
}
