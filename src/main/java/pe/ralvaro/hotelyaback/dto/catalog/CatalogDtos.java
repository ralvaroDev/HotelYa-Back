package pe.ralvaro.hotelyaback.dto.catalog;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

import pe.ralvaro.hotelyaback.model.DetailKind;
import pe.ralvaro.hotelyaback.model.RateMode;

public final class CatalogDtos {
    private CatalogDtos() {
    }

    public record HotelSummary(Long id, String code, String name, String description, String location, String logoPath) {
    }

    public record HotelDetail(Long id, String code, String name, String description, String address, String location,
                              String phone, String logoPath, String facadePath, String videoPath, BigDecimal latitude,
                              BigDecimal longitude, String openingHours, String checkInOutConditions,
                              Boolean hasParking, String mapUrl, LocalTime openingTime, LocalTime closingTime,
                              List<RoomTypeDetail> roomTypes, List<StayCardInfo> stayCards,
                              LocalTime nightCheckIn, LocalTime nightCheckOut, boolean acceptsReservations) {
    }

    public record RoomTypeDetail(Long id, String code, String name, String description,
                                 List<Photo> photos, List<Detail> details, List<RateInfo> rates, Integer totalUnits,
                                 Integer availableUnits) {
    }

    public record StayCardInfo(String title, String description) {
    }

    public record Photo(String path, String altText) {
    }

    public record Detail(DetailKind kind, String text) {
    }

    public record RateInfo(RateMode mode, BigDecimal amount, String currency, Integer packageHours,
                           BigDecimal additionalHourAmount, boolean simulated,
                           Integer discountPercent, BigDecimal effectiveAmount) {
    }
}
