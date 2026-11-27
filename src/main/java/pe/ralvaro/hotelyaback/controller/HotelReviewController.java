package pe.ralvaro.hotelyaback.controller;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import pe.ralvaro.hotelyaback.dto.request.ReviewWrite;
import pe.ralvaro.hotelyaback.service.HotelReviewService;
import pe.ralvaro.hotelyaback.service.HotelReviewService.*;

@RestController
@RequestMapping("/api/hotels/{hotelId}/reviews")
public class HotelReviewController {
    private final HotelReviewService reviews;

    public HotelReviewController(HotelReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping
    public ReviewPage list(@PathVariable Long hotelId, @RequestParam(required = false) String before) {
        return reviews.list(hotelId, before);
    }

    @GetMapping("/me")
    public ResponseEntity<ReviewStatus> status(@PathVariable Long hotelId, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(reviews.status(hotelId, Long.valueOf(jwt.getSubject())));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Review publish(@PathVariable Long hotelId, @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReviewWrite body) {
        return reviews.publish(hotelId, Long.valueOf(jwt.getSubject()), body);
    }
}
