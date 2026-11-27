package pe.ralvaro.hotelyaback.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "hotel_review")
public class HotelReview {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long hotelId;
    private Long ownerId;
    private String roomTypeName;
    private String comment;
    private Instant createdAt;

    protected HotelReview() {
    }

    public HotelReview(Long hotelId, Long ownerId, String roomTypeName, String comment) {
        this.hotelId = hotelId;
        this.ownerId = ownerId;
        this.roomTypeName = roomTypeName;
        this.comment = comment;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getRoomTypeName() { return roomTypeName; }
    public String getComment() { return comment; }
    public Instant getCreatedAt() { return createdAt; }
}
