package pe.ralvaro.hotelyaback.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import pe.ralvaro.hotelyaback.model.RateMode;

public record RoomWrite(@NotBlank(message = "Este campo es obligatorio.") @Size(max = 200, message = "Máximo 200 caracteres.") String name, @NotBlank(message = "Este campo es obligatorio.") @Size(max = 10000, message = "Máximo 10000 caracteres.") String description, @NotNull(message = "Este campo es obligatorio.") @PositiveOrZero Integer displayOrder, @NotNull(message = "Este campo es obligatorio.") @PositiveOrZero Integer totalUnits,
                        @NotNull(message = "Este campo es obligatorio.") @PositiveOrZero Integer availableUnits, String photoScope, @Size(max = 50) List<@NotNull(message = "Este campo es obligatorio.") @Valid RoomPhotoWrite> photos, @Size(max = 100) List<@NotNull(message = "Este campo es obligatorio.") @Valid RoomDetailWrite> details,
                        @Size(max = 3) List<@NotNull(message = "Este campo es obligatorio.") @Valid RoomRateWrite> rates, Map<RateMode, BigDecimal> rateDiscounts) {
    public RoomWrite(String name, String description, Integer displayOrder, Integer totalUnits, Integer availableUnits,
                     String photoScope, List<RoomPhotoWrite> photos, List<RoomDetailWrite> details, List<RoomRateWrite> rates) {
        this(name, description, displayOrder, totalUnits, availableUnits, photoScope, photos, details, rates, null);
    }

    public RoomWrite {
        name = name == null ? null : name.trim();
        description = description == null ? null : description.trim();
    }
}
