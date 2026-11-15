package pe.ralvaro.hotelyaback.dto.request;

import jakarta.validation.constraints.*;
import pe.ralvaro.hotelyaback.model.DetailKind;

public record RoomDetailWrite(@NotNull(message = "Este campo es obligatorio.") DetailKind kind, @NotBlank(message = "Este campo es obligatorio.") @Size(max = 5000) String text) {
    public RoomDetailWrite { text = text == null ? null : text.trim(); }
}
