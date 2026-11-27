package pe.ralvaro.hotelyaback.dto.response;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Slice;
import pe.ralvaro.hotelyaback.model.RateMode;
import pe.ralvaro.hotelyaback.model.Reservation;

public final class ReservationDtos {
    private ReservationDtos() {}

    public record Slot(Instant startsAt, Instant endsAt, boolean available) {}

    public record Availability(LocalDate today, BigDecimal total, String currency, List<Slot> slots) {}

    public record Confirmation(@NotNull @Positive Long hotelId, @NotNull @Positive Long roomTypeId,
                               @NotNull RateMode mode, @Positive int quantity,
                               @NotNull Instant startsAt, @NotNull Instant endsAt,
                               @NotNull @Positive BigDecimal total,
                               @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
                               @NotNull UUID requestId) {}

    public record Detail(UUID code, Long hotelId, String hotelName, String roomName, String guestEmail,
                         RateMode mode, int quantity, Instant startsAt, Instant endsAt,
                         String currency, BigDecimal total, Instant createdAt, String status) {
        public static Detail from(Reservation r) {
            return new Detail(r.code, r.hotelId, r.hotelName, r.roomName, r.guestEmail, r.mode, r.quantity,
                    r.startsAt, r.endsAt, r.currency, r.total, r.createdAt, "CONFIRMED");
        }
    }

    public record Page(List<Detail> items, boolean hasMore) {
        public static Page from(Slice<Reservation> rows) {
            return new Page(rows.map(Detail::from).getContent(), rows.hasNext());
        }
    }
}
