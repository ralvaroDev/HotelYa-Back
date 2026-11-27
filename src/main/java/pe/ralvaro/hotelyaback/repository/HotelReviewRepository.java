package pe.ralvaro.hotelyaback.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import pe.ralvaro.hotelyaback.model.HotelReview;

public interface HotelReviewRepository extends JpaRepository<HotelReview, Long> {
    boolean existsByHotelIdAndOwnerId(Long hotelId, Long ownerId);
    Optional<HotelReview> findByHotelIdAndId(Long hotelId, Long id);
    List<HotelReview> findByHotelIdOrderByCreatedAtDescIdDesc(Long hotelId, Pageable page);

    @Query("""
            select r from HotelReview r where r.hotelId = :hotelId
            and (r.createdAt < :createdAt or (r.createdAt = :createdAt and r.id < :id))
            order by r.createdAt desc, r.id desc
            """)
    List<HotelReview> findEarlier(Long hotelId, Instant createdAt, Long id, Pageable page);
}
