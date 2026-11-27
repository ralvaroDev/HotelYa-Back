package pe.ralvaro.hotelyaback.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pe.ralvaro.hotelyaback.dto.request.StayCardWrite;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import pe.ralvaro.hotelyaback.dto.catalog.CatalogDtos.StayCardInfo;
import pe.ralvaro.hotelyaback.dto.request.HotelWrite;
import pe.ralvaro.hotelyaback.dto.request.PublicationRequest;
import pe.ralvaro.hotelyaback.dto.request.RoomWrite;
import pe.ralvaro.hotelyaback.dto.response.OwnerHotelResponse;
import pe.ralvaro.hotelyaback.service.OwnerHotelService;

@RestController
@RequestMapping("/api/owner/hotel")
public class OwnerHotelController {
    private final OwnerHotelService service;

    public OwnerHotelController(OwnerHotelService service) {
        this.service = service;
    }

    private Long owner(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    @GetMapping
    public OwnerHotelResponse get(@AuthenticationPrincipal Jwt jwt) {
        return service.read(owner(jwt));
    }

    @GetMapping("/exists")
    public java.util.Map<String, Boolean> exists(@AuthenticationPrincipal Jwt jwt) {
        return java.util.Map.of("hasHotel", service.hasHotel(owner(jwt)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OwnerHotelResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody HotelWrite request) {
        return service.create(owner(jwt), request);
    }

    @PutMapping
    public OwnerHotelResponse update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody HotelWrite request) {
        return service.update(owner(jwt), request);
    }

    @PutMapping("/publication")
    public OwnerHotelResponse publication(@AuthenticationPrincipal Jwt jwt, @RequestBody PublicationRequest request) {
        return service.publication(owner(jwt), request.published());
    }

    @PostMapping("/room-types")
    @ResponseStatus(HttpStatus.CREATED)
    public OwnerHotelResponse add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RoomWrite request) {
        return service.saveRoom(owner(jwt), null, request);
    }

    @PutMapping("/room-types/{id}")
    public OwnerHotelResponse updateRoom(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody RoomWrite request) {
        return service.saveRoom(owner(jwt), id, request);
    }

    @DeleteMapping("/room-types/{id}")
    public OwnerHotelResponse deleteRoom(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.deleteRoom(owner(jwt), id);
    }

    @PutMapping("/stay-cards")
    public OwnerHotelResponse cards(@AuthenticationPrincipal Jwt jwt, @RequestBody @NotNull @Size(max = 20) @Valid List<@NotNull @Valid StayCardWrite> request) {
        return service.cards(owner(jwt), request.stream().map(card -> new StayCardInfo(card.title(), card.description())).toList());
    }
}
