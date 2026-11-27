package pe.ralvaro.hotelyaback.dto.response;

import java.time.LocalDate;
import java.util.List;
import pe.ralvaro.hotelyaback.model.RateMode;

public record ReservationReport(String hotelName, LocalDate from, LocalDate to, long total,
                                List<DayCount> byDate, List<HourCount> byHour,
                                List<WeekdayCount> byWeekday, List<RoomCount> byRoom,
                                List<ModeCount> byMode) {
    public record DayCount(LocalDate date, long count) {}
    public record HourCount(int hour, long count) {}
    public record WeekdayCount(int weekday, long count) {}
    public record RoomCount(long roomTypeId, String name, long count) {}
    public record ModeCount(RateMode mode, long count) {}
}
