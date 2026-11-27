package pe.ralvaro.hotelyaback.controller;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import pe.ralvaro.hotelyaback.dto.response.ReservationDtos.*;
import pe.ralvaro.hotelyaback.model.RateMode;
import pe.ralvaro.hotelyaback.service.ReservationService;

@RestController
@RequestMapping("/api")
public class ReservationController {
    private final ReservationService service;

    public ReservationController(ReservationService service) {
        this.service = service;
    }

    @GetMapping("/hotels/{hotelId}/room-types/{roomId}/availability")
    public Availability availability(@PathVariable Long hotelId, @PathVariable Long roomId,
                                     @RequestParam RateMode mode, @RequestParam int quantity,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.availability(hotelId, roomId, mode, quantity, date);
    }

    @PostMapping("/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    public Detail confirm(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Confirmation request) {
        return service.confirm(accountId(jwt), request);
    }

    @GetMapping("/reservations")
    public Page mine(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "0") int page) {
        return service.forGuest(accountId(jwt), page);
    }

    @GetMapping("/reservations/{code}")
    public Detail receipt(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID code) {
        return service.receipt(accountId(jwt), code);
    }

    @GetMapping("/owner/hotel/reservations")
    public Page hotelReservations(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "0") int page) {
        return service.forOwner(accountId(jwt), page);
    }

    private static Long accountId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
