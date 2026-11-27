package pe.ralvaro.hotelyaback.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ReviewWrite(
        @NotNull(message = "Selecciona un tipo de habitación.")
        @Positive(message = "Selecciona un tipo de habitación válido.") Long roomTypeId,
        @NotBlank(message = "Escribe tu reseña.")
        @Size(max = 1000, message = "Usa como máximo 1.000 caracteres.") String comment) {
}
