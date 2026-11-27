package pe.ralvaro.hotelyaback.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.ralvaro.hotelyaback.model.Reservation;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {
    Optional<Reservation> findByAccountIdAndHotelIdAndRequestId(Long accountId, Long hotelId, UUID requestId);

    Optional<Reservation> findByCodeAndAccountId(UUID code, Long accountId);

    Slice<Reservation> findByAccountIdOrderByCreatedAtDescCodeDesc(Long accountId, Pageable page);

    Slice<Reservation> findByHotelIdOrderByStartsAtDescCodeDesc(Long hotelId, Pageable page);

    List<Reservation> findByRoomTypeIdAndEndsAtAfterAndStartsAtBefore(Long roomTypeId, Instant from, Instant to);

    List<Reservation> findByRoomTypeIdAndEndsAtAfter(Long roomTypeId, Instant from);

    boolean existsByRoomTypeIdAndEndsAtAfter(Long roomTypeId, Instant from);
}
