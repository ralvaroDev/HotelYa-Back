package pe.ralvaro.hotelyaback.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reservation")
public class Reservation {
    @Id
    public UUID code;
    public UUID requestId;
    public Long accountId;
    public Long hotelId;
    public Long roomTypeId;
    public String hotelName;
    public String roomName;
    public String guestEmail;
    @Enumerated(EnumType.STRING)
    public RateMode mode;
    public int quantity;
    public Instant startsAt;
    public Instant endsAt;
    public String currency;
    public BigDecimal total;
    public Instant createdAt;
}
