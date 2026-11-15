package pe.ralvaro.hotelyaback.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StayCardWrite(
        @NotBlank(message = "Este campo es obligatorio.") @Size(max = 200, message = "Máximo 200 caracteres.") String title,
        @NotBlank(message = "Este campo es obligatorio.") @Size(max = 5000) String description) {
    public StayCardWrite {
        title = title == null ? null : title.trim();
        description = description == null ? null : description.trim();
    }
}
