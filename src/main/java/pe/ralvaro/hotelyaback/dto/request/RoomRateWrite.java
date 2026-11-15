package pe.ralvaro.hotelyaback.dto.request;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

import pe.ralvaro.hotelyaback.model.RateMode;

public record RoomRateWrite(@NotNull(message = "Este campo es obligatorio.") RateMode mode, @NotNull(message = "Este campo es obligatorio.") @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount, @Positive Integer packageHours, String currency) {
}
