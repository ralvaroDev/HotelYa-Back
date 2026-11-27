package pe.ralvaro.hotelyaback.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.SliceImpl;
import pe.ralvaro.hotelyaback.dto.response.ReservationDtos.Confirmation;
import pe.ralvaro.hotelyaback.exception.ApiFailure;
import pe.ralvaro.hotelyaback.model.*;
import pe.ralvaro.hotelyaback.repository.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static pe.ralvaro.hotelyaback.service.ReservationService.HOTEL_ZONE;

class ReservationServiceTests {
    private final ReservationRepository reservations = mock(ReservationRepository.class);
    private final HotelRepository hotels = mock(HotelRepository.class);
    private final RoomTypeRepository rooms = mock(RoomTypeRepository.class);
    private final OwnerAccountRepository accounts = mock(OwnerAccountRepository.class);
    private final ReservationService service = new ReservationService(reservations, hotels, rooms, accounts);
    private final Hotel hotel = spy(new Hotel("hotel", "Hotel", "Descripción", "Dirección", "Lima", null, null, null, null));
    private final RoomType room = spy(new RoomType(hotel, "doble", "Doble", "Descripción", 0));
    private final LocalDate day = LocalDate.now(HOTEL_ZONE).plusDays(1);
    private final Instant start = day.atTime(8, 0).atZone(HOTEL_ZONE).toInstant();
    private final Instant end = start.plusSeconds(3600);

    @BeforeEach
    void configure() {
        doReturn(1L).when(hotel).getId();
        doReturn(2L).when(room).getId();
        hotel.assignOwner(3L);
        room.update("Doble", "Descripción", 0, 1, 0);
        room.getRates().add(new Rate(room, RateMode.HOUR, new BigDecimal("20.00"), "PEN", null, null, false, 25));
        when(hotels.findById(1L)).thenReturn(Optional.of(hotel));
        when(hotels.findByIdForUpdate(1L)).thenReturn(Optional.of(hotel));
        when(rooms.findById(2L)).thenReturn(Optional.of(room));
        when(reservations.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void dailyAvailabilityUsesWholeHoursAndCountsOnlyActualOverlap() {
        hotel.updateLocationAndHours(null, LocalTime.of(7, 30), LocalTime.of(10, 30));
        when(reservations.findByRoomTypeIdAndEndsAtAfterAndStartsAtBefore(2L, start, end.plusSeconds(3600)))
                .thenReturn(List.of(occupied(start, end)));
        var result = service.availability(1L, 2L, RateMode.HOUR, 1, day);
        assertEquals(new BigDecimal("15.00"), result.total());
        assertEquals(List.of(start, end), result.slots().stream().map(slot -> slot.startsAt()).toList());
        assertFalse(result.slots().getFirst().available());
        assertTrue(result.slots().getLast().available());
        hotel.updateLocationAndHours(null, null, null);
        assertEquals(24, service.availability(1L, 2L, RateMode.HOUR, 1, day).slots().size());
    }

    @Test
    void ratesRequireRealPricesAndNightSettings() {
        assertEquals(409, assertThrows(ApiFailure.class, () -> service.availability(1L, 2L, RateMode.NIGHT, 1, day)).status);
        var night = new Rate(room, RateMode.NIGHT, new BigDecimal("80.00"), "PEN", null, null, false);
        room.getRates().add(night);
        hotel.updateNightHours(LocalTime.of(14, 0), LocalTime.of(11, 0));
        var slot = service.availability(1L, 2L, RateMode.NIGHT, 2, day).slots().getFirst();
        assertEquals(day.plusDays(2).atTime(11, 0).atZone(HOTEL_ZONE).toInstant(), slot.endsAt());
        assertNull(ReservationService.window(hotel, night, 1, day.atTime(15, 0)));
        hotel.setPublished(false);
        assertEquals(404, assertThrows(ApiFailure.class, () -> service.availability(1L, 2L, RateMode.HOUR, 1, day)).status);
    }

    @Test
    void guestConfirmationUsesPriceSnapshotAndReturnsSameReceiptAfterRetry() {
        var request = request(start, "15.00");
        when(accounts.findById(7L)).thenReturn(Optional.of(new OwnerAccount("guest@example.com", "unused")));
        var detail = service.confirm(7L, request);
        assertEquals("Doble", detail.roomName());
        assertEquals("guest@example.com", detail.guestEmail());

        var saved = ArgumentCaptor.forClass(Reservation.class);
        verify(reservations).save(saved.capture());
        when(reservations.findByAccountIdAndHotelIdAndRequestId(7L, 1L, request.requestId()))
                .thenReturn(Optional.of(saved.getValue()));
        assertEquals(detail, service.confirm(7L, request));
        var different = new Confirmation(1L, 2L, RateMode.HOUR, 1, start, end, new BigDecimal("16.00"), "PEN", request.requestId());
        assertEquals(409, assertThrows(ApiFailure.class, () -> service.confirm(7L, different)).status);
        verify(reservations, times(1)).save(any());
    }

    @Test
    void confirmationRejectsInvalidStartChangedPriceAndAnOccupiedRoom() {
        assertEquals(400, assertThrows(ApiFailure.class, () -> service.confirm(7L, request(start.plusSeconds(60), "15.00"))).status);
        assertEquals(409, assertThrows(ApiFailure.class, () -> service.confirm(7L, request(start, "20.00"))).status);
        when(reservations.findByRoomTypeIdAndEndsAtAfterAndStartsAtBefore(2L, start, end)).thenReturn(List.of(occupied(start, end)));
        assertEquals(409, assertThrows(ApiFailure.class, () -> service.confirm(7L, request(start, "15.00"))).status);
        verify(reservations, never()).save(any());
    }

    @Test
    void privateListingsScopeLookupsToAccountAndHotel() {
        var code = UUID.randomUUID();
        when(reservations.findByAccountIdOrderByCreatedAtDescCodeDesc(eq(7L), any())).thenReturn(new SliceImpl<>(List.of()));
        when(reservations.findByHotelIdOrderByStartsAtDescCodeDesc(eq(1L), any())).thenReturn(new SliceImpl<>(List.of()));
        when(hotels.findByOwnerId(3L)).thenReturn(Optional.of(hotel));
        assertTrue(service.forGuest(7L, 0).items().isEmpty());
        assertTrue(service.forOwner(3L, 0).items().isEmpty());
        assertEquals(404, assertThrows(ApiFailure.class, () -> service.forOwner(7L, 0)).status);
        assertEquals(404, assertThrows(ApiFailure.class, () -> service.receipt(7L, code)).status);
        assertEquals(400, assertThrows(ApiFailure.class, () -> service.forGuest(7L, -1)).status);
    }

    private Confirmation request(Instant requestedStart, String total) {
        return new Confirmation(1L, 2L, RateMode.HOUR, 1, requestedStart, end, new BigDecimal(total), "PEN", UUID.randomUUID());
    }

    private static Reservation occupied(Instant start, Instant end) {
        var reservation = new Reservation();
        reservation.startsAt = start;
        reservation.endsAt = end;
        return reservation;
    }
}
