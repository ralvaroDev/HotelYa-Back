package pe.ralvaro.hotelyaback.dto.request;

import jakarta.validation.constraints.*;

public record RoomPhotoWrite(@NotBlank(message = "Este campo es obligatorio.") String path) {
}
