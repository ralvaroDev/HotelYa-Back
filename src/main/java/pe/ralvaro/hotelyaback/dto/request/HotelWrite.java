package pe.ralvaro.hotelyaback.dto.request;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalTime;

public record HotelWrite(@NotBlank(message = "Este campo es obligatorio.") @Size(max = 200, message = "Máximo 200 caracteres.") String name, @NotBlank(message = "Este campo es obligatorio.") @Size(max = 10000, message = "Máximo 10000 caracteres.") String description, @NotBlank(message = "Este campo es obligatorio.") @Size(max = 500) String address, @NotBlank(message = "Este campo es obligatorio.") @Size(max = 200, message = "Máximo 200 caracteres.") String location, String phone,
                         String logoPath, String facadePath, String videoPath,
                         BigDecimal latitude, BigDecimal longitude, @Size(max = 5000) String openingHours, @Size(max = 5000) String checkInOutConditions,
                         Boolean hasParking, String mapUrl, LocalTime openingTime, LocalTime closingTime,
                         LocalTime nightCheckIn, LocalTime nightCheckOut) {
    public HotelWrite(String name, String description, String address, String location, String phone,
                      String logoPath, String facadePath, String videoPath, BigDecimal latitude,
                      BigDecimal longitude, String openingHours, String checkInOutConditions,
                      Boolean hasParking, String mapUrl, LocalTime openingTime, LocalTime closingTime) {
        this(name, description, address, location, phone, logoPath, facadePath, videoPath, latitude, longitude,
                openingHours, checkInOutConditions, hasParking, mapUrl, openingTime, closingTime, null, null);
    }

    public HotelWrite {
        name = name == null ? null : name.trim();
        description = description == null ? null : description.trim();
        address = address == null ? null : address.trim();
        location = location == null ? null : location.trim();
        openingHours = openingHours == null ? null : openingHours.trim();
        checkInOutConditions = checkInOutConditions == null ? null : checkInOutConditions.trim();
    }
}
