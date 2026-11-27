package pe.ralvaro.hotelyaback.service;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.IntStream;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.ralvaro.hotelyaback.dto.response.ReservationDtos.*;
import pe.ralvaro.hotelyaback.exception.ApiFailure;
import pe.ralvaro.hotelyaback.model.*;
import pe.ralvaro.hotelyaback.repository.*;

@Service
@Transactional(readOnly = true)
public class ReservationService {
    static final ZoneId HOTEL_ZONE = ZoneId.of("America/Lima");
    private static final Instant BOOKING_DATE_LIMIT = LocalDate.of(10000, 1, 1).atStartOfDay(HOTEL_ZONE).toInstant();
    private static final int PAGE_SIZE = 20;

    private final ReservationRepository reservations;
    private final HotelRepository hotels;
    private final RoomTypeRepository rooms;
    private final OwnerAccountRepository accounts;

    public ReservationService(ReservationRepository reservations, HotelRepository hotels, RoomTypeRepository rooms,
                              OwnerAccountRepository accounts) {
        this.reservations = reservations;
        this.hotels = hotels;
        this.rooms = rooms;
        this.accounts = accounts;
    }

    public Availability availability(Long hotelId, Long roomId, RateMode mode, int quantity, LocalDate date) {
        var now = Instant.now();
        var today = now.atZone(HOTEL_ZONE).toLocalDate();
        var day = date == null ? today : date;
        if (day.isBefore(today) || day.getYear() > 9999) throw ApiFailure.field("date", "Selecciona una fecha vigente.");
        var hotel = hotels.findById(hotelId).orElseThrow(ReservationService::notFound);
        var room = findRoom(hotel, roomId);
        var rate = findRate(hotel, room, mode);
        var starts = mode == RateMode.NIGHT
                ? List.of(day.atTime(hotel.getNightCheckIn()))
                : IntStream.range(0, 24).mapToObj(hour -> day.atTime(hour, 0)).toList();
        var windows = starts.stream().map(start -> window(hotel, rate, quantity, start))
                .filter(Objects::nonNull).toList();
        var occupied = windows.isEmpty() ? List.<Reservation>of()
                : reservations.findByRoomTypeIdAndEndsAtAfterAndStartsAtBefore(roomId,
                        windows.getFirst().start, windows.getLast().end);
        var slots = windows.stream().map(slot -> new Slot(slot.start, slot.end,
                !slot.start.isBefore(now) && peakOccupancy(occupied, slot.start, slot.end) < room.getTotalUnits())).toList();
        return new Availability(today, total(rate, quantity), rate.getCurrency(), slots);
    }

    @Transactional
    public Detail confirm(Long accountId, Confirmation request) {
        var hotel = hotels.findByIdForUpdate(request.hotelId()).orElseThrow(ReservationService::notFound);
        var previous = reservations.findByAccountIdAndHotelIdAndRequestId(accountId, request.hotelId(), request.requestId());
        if (previous.isPresent()) {
            var r = previous.get();
            if (r.roomTypeId.equals(request.roomTypeId()) && r.mode == request.mode() && r.quantity == request.quantity()
                    && r.startsAt.equals(request.startsAt()) && r.endsAt.equals(request.endsAt())
                    && r.total.compareTo(request.total()) == 0 && r.currency.equals(request.currency()))
                return Detail.from(r);
            throw new ApiFailure(409, "La confirmación ya corresponde a otra selección.");
        }

        var now = Instant.now();
        if (request.startsAt().isBefore(now) || !request.startsAt().isBefore(BOOKING_DATE_LIMIT))
            throw ApiFailure.field("startsAt", "Selecciona una fecha vigente.");
        var start = request.startsAt().atZone(HOTEL_ZONE).toLocalDateTime();
        if (!start.equals(start.truncatedTo(ChronoUnit.HOURS)))
            throw ApiFailure.field("startsAt", "Selecciona una hora en punto.");
        var room = findRoom(hotel, request.roomTypeId());
        var rate = findRate(hotel, room, request.mode());
        var window = window(hotel, rate, request.quantity(), start);
        var total = total(rate, request.quantity());
        if (window == null || !window.end.equals(request.endsAt())
                || total.compareTo(request.total()) != 0 || !rate.getCurrency().equals(request.currency()))
            throw new ApiFailure(409, "El horario o el precio cambió. Revisa la nueva disponibilidad.");
        var occupied = reservations.findByRoomTypeIdAndEndsAtAfterAndStartsAtBefore(room.getId(), window.start, window.end);
        if (peakOccupancy(occupied, window.start, window.end) >= room.getTotalUnits())
            throw new ApiFailure(409, "Ese horario se agotó. Selecciona otro horario.");

        var reservation = new Reservation();
        reservation.code = UUID.randomUUID();
        reservation.requestId = request.requestId();
        reservation.accountId = accountId;
        reservation.hotelId = hotel.getId();
        reservation.roomTypeId = room.getId();
        reservation.hotelName = hotel.getName();
        reservation.roomName = room.getName();
        reservation.guestEmail = accounts.findById(accountId).orElseThrow(
                () -> new ApiFailure(401, "Inicia sesión para continuar.")).email;
        reservation.mode = rate.getMode();
        reservation.quantity = request.quantity();
        reservation.startsAt = window.start;
        reservation.endsAt = window.end;
        reservation.total = total;
        reservation.currency = rate.getCurrency();
        reservation.createdAt = now.truncatedTo(ChronoUnit.MICROS);
        return Detail.from(reservations.save(reservation));
    }

    public Detail receipt(Long accountId, UUID code) {
        return reservations.findByCodeAndAccountId(code, accountId).map(Detail::from)
                .orElseThrow(() -> new ApiFailure(404, "Reserva no encontrada."));
    }

    public Page forGuest(Long accountId, int page) {
        return Page.from(reservations.findByAccountIdOrderByCreatedAtDescCodeDesc(accountId, page(page)));
    }

    public Page forOwner(Long accountId, int page) {
        var hotel = hotels.findByOwnerId(accountId).orElseThrow(ReservationService::notFound);
        return Page.from(reservations.findByHotelIdOrderByStartsAtDescCodeDesc(hotel.getId(), page(page)));
    }

    private static Pageable page(int page) {
        if (page < 0 || page > Integer.MAX_VALUE / PAGE_SIZE) throw ApiFailure.field("page", "Página inválida.");
        return PageRequest.of(page, PAGE_SIZE);
    }

    private RoomType findRoom(Hotel hotel, Long roomId) {
        if (!hotel.isPublished()) throw notFound();
        return rooms.findById(roomId).filter(room -> room.getHotel().getId().equals(hotel.getId()))
                .orElseThrow(ReservationService::notFound);
    }

    private static Rate findRate(Hotel hotel, RoomType room, RateMode mode) {
        if (hotel.getOwnerId() == null || room.getTotalUnits() == null || room.getTotalUnits() <= 0
                || (mode == RateMode.NIGHT && (hotel.getNightCheckIn() == null || hotel.getNightCheckOut() == null)))
            throw new ApiFailure(409, "Esta modalidad no está disponible para reservas web.");
        return room.getRates().stream().filter(rate -> rate.getMode() == mode && !rate.getSimulated())
                .findFirst().orElseThrow(() -> new ApiFailure(409, "Esta tarifa no está disponible para reservas web."));
    }

    private static BigDecimal total(Rate rate, int quantity) {
        return rate.getEffectiveAmount().multiply(BigDecimal.valueOf(quantity));
    }

    static Window window(Hotel hotel, Rate rate, int quantity, LocalDateTime start) {
        if (quantity < 1) throw ApiFailure.field("quantity", "Introduce una cantidad entera mayor que cero.");
        var day = start.toLocalDate();
        LocalDateTime end;
        try {
            if (rate.getMode() == RateMode.NIGHT) {
                if (!start.toLocalTime().equals(hotel.getNightCheckIn())) return null;
                end = day.plusDays(quantity).atTime(hotel.getNightCheckOut());
            } else {
                long hours = rate.getMode() == RateMode.PACKAGE ? (long) rate.getPackageHours() * quantity : quantity;
                end = start.plusHours(hours);
                if (!fitsOpeningHours(hotel, start, end)) return null;
            }
        } catch (DateTimeException | ArithmeticException e) {
            throw ApiFailure.field("quantity", "Selecciona una estancia más corta.");
        }
        if (end.getYear() > 9999) throw ApiFailure.field("quantity", "Selecciona una estancia más corta.");
        return new Window(start.atZone(HOTEL_ZONE).toInstant(), end.atZone(HOTEL_ZONE).toInstant());
    }

    private static boolean fitsOpeningHours(Hotel hotel, LocalDateTime start, LocalDateTime end) {
        var opening = hotel.getOpeningTime();
        var closing = hotel.getClosingTime();
        if (opening == null || opening.equals(closing)) return true;
        var day = start.toLocalDate();
        var opensAt = day.atTime(opening);
        var closesAt = day.atTime(closing);
        if (closing.isBefore(opening)) {
            if (start.isBefore(opensAt)) opensAt = opensAt.minusDays(1);
            else closesAt = closesAt.plusDays(1);
        }
        return !start.isBefore(opensAt) && !end.isAfter(closesAt);
    }

    static int peakOccupancy(List<Reservation> reservations, Instant start, Instant end) {
        var changes = new TreeMap<Instant, Integer>();
        for (var reservation : reservations) {
            var from = reservation.startsAt.isAfter(start) ? reservation.startsAt : start;
            var until = reservation.endsAt.isBefore(end) ? reservation.endsAt : end;
            if (from.isBefore(until)) {
                changes.merge(from, 1, Integer::sum);
                changes.merge(until, -1, Integer::sum);
            }
        }
        int count = 0;
        int peak = 0;
        for (int change : changes.values()) {
            count += change;
            peak = Math.max(peak, count);
        }
        return peak;
    }

    private static ApiFailure notFound() {
        return new ApiFailure(404, "Hotel o tipo de habitación no encontrado.");
    }

    record Window(Instant start, Instant end) {}
}
