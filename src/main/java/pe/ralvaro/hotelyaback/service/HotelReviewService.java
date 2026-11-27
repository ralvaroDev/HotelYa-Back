package pe.ralvaro.hotelyaback.service;

import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.ralvaro.hotelyaback.dto.request.ReviewWrite;
import pe.ralvaro.hotelyaback.exception.ApiFailure;
import pe.ralvaro.hotelyaback.model.HotelReview;
import pe.ralvaro.hotelyaback.repository.HotelRepository;
import pe.ralvaro.hotelyaback.repository.HotelReviewRepository;
import pe.ralvaro.hotelyaback.repository.RoomTypeRepository;

@Service
@Transactional(readOnly = true)
public class HotelReviewService {
    private static final int PAGE_SIZE = 3;
    private static final PageRequest PAGE = PageRequest.of(0, PAGE_SIZE + 1);

    public record Review(Long id, String roomTypeName, String comment, Instant createdAt) {
        static Review from(HotelReview review) {
            return new Review(review.getId(), review.getRoomTypeName(), review.getComment(), review.getCreatedAt());
        }
    }

    public record ReviewPage(List<Review> items, String nextCursor) {}
    public record ReviewStatus(boolean reviewed) {}

    private final HotelRepository hotels;
    private final RoomTypeRepository rooms;
    private final HotelReviewRepository reviews;

    public HotelReviewService(HotelRepository hotels, RoomTypeRepository rooms, HotelReviewRepository reviews) {
        this.hotels = hotels;
        this.rooms = rooms;
        this.reviews = reviews;
    }

    private void requirePublished(Long hotelId) {
        if (!hotels.existsByIdAndPublishedTrue(hotelId))
            throw new ApiFailure(404, "Hotel no encontrado.");
    }

    public ReviewPage list(Long hotelId, String before) {
        requirePublished(hotelId);
        List<HotelReview> result;
        if (before == null) {
            result = reviews.findByHotelIdOrderByCreatedAtDescIdDesc(hotelId, PAGE);
        } else {
            var anchor = reviews.findByHotelIdAndId(hotelId, cursorId(before))
                    .orElseThrow(() -> ApiFailure.field("before", "El cursor no es válido para este hotel."));
            result = reviews.findEarlier(hotelId, anchor.getCreatedAt(), anchor.getId(), PAGE);
        }
        var items = result.stream().limit(PAGE_SIZE).map(Review::from).toList();
        return new ReviewPage(items, result.size() > PAGE_SIZE ? items.getLast().id().toString() : null);
    }

    private static Long cursorId(String before) {
        try {
            return Long.valueOf(before);
        } catch (NumberFormatException e) {
            throw ApiFailure.field("before", "El cursor no es válido.");
        }
    }

    public ReviewStatus status(Long hotelId, Long accountId) {
        requirePublished(hotelId);
        return new ReviewStatus(reviews.existsByHotelIdAndOwnerId(hotelId, accountId));
    }

    @Transactional
    public Review publish(Long hotelId, Long accountId, ReviewWrite request) {
        requirePublished(hotelId);
        if (reviews.existsByHotelIdAndOwnerId(hotelId, accountId)) throw duplicate();
        var room = rooms.findById(request.roomTypeId())
                .filter(type -> type.getHotel().getId().equals(hotelId))
                .orElseThrow(() -> ApiFailure.field("roomTypeId", "Selecciona un tipo de habitación de este hotel."));
        String comment = request.comment().strip();
        if (comment.isEmpty() || comment.indexOf(0) >= 0)
            throw ApiFailure.field("comment", "Escribe una reseña válida.");
        try {
            return Review.from(reviews.saveAndFlush(new HotelReview(hotelId, accountId, room.getName(), comment)));
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "hotel_review_hotel_owner_key".equals(violation.getConstraintName())) throw duplicate();
            throw e;
        }
    }

    private static ApiFailure duplicate() {
        return new ApiFailure(409, "Ya publicaste una reseña para este hotel.");
    }
}
