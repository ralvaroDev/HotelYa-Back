package pe.ralvaro.hotelyaback.dto.request;

import jakarta.validation.constraints.*;
import pe.ralvaro.hotelyaback.validation.Registration;
import pe.ralvaro.hotelyaback.validation.Utf8Password;

public record AuthCredentialsRequest(
        @NotBlank(message = "Este campo es obligatorio.") @Email @Size(max = 254) @Pattern(regexp = "[^\\s@]+@[^\\s@]+\\.[^\\s@]+") String email,
        @NotNull(message = "Este campo es obligatorio.") @Utf8Password(groups = Registration.class) String password) {
    public AuthCredentialsRequest { email = email == null ? null : email.trim(); }
}
