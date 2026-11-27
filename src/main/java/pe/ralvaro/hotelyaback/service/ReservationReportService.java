package pe.ralvaro.hotelyaback.service;

import static pe.ralvaro.hotelyaback.service.ReservationService.HOTEL_ZONE;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.ralvaro.hotelyaback.dto.response.ReservationReport;
import pe.ralvaro.hotelyaback.dto.response.ReservationReport.*;
import pe.ralvaro.hotelyaback.exception.ApiFailure;
import pe.ralvaro.hotelyaback.model.RateMode;
import pe.ralvaro.hotelyaback.repository.HotelRepository;

@Service
@Transactional(readOnly = true)
public class ReservationReportService {
    private static final String FILTER = "WHERE hotel_id = ? AND starts_at >= ? AND starts_at < ?";
    private static final String SUMMARY = """
            WITH arrivals AS (
                SELECT timezone(?, starts_at) AS arrival, room_type_id, room_name, mode
                FROM {schema}.reservation
            """ + FILTER + """

            ), counts AS (
                SELECT arrival::date AS arrival_date, extract(hour FROM arrival)::int AS arrival_hour,
                       extract(isodow FROM arrival)::int AS weekday, room_type_id, mode,
                       max(room_name) AS saved_room_name, count(*) AS reservations
                FROM arrivals
                GROUP BY GROUPING SETS ((arrival::date), (extract(hour FROM arrival)::int),
                                       (extract(isodow FROM arrival)::int), (room_type_id), (mode))
            )
            SELECT counts.*, coalesce(room_type.name, counts.saved_room_name) AS display_name
            FROM counts LEFT JOIN {schema}.room_type ON room_type.id = counts.room_type_id
            """;
    private static final String EXPORT = """
            SELECT code, room_name, guest_email, mode, quantity, starts_at, ends_at, total, currency, created_at
            FROM {schema}.reservation
            """ + FILTER + " ORDER BY starts_at, code";
    private static final String[] HEADERS = {"Fecha de llegada", "Hora de llegada", "Fecha de salida", "Hora de salida",
            "Habitación", "Modalidad", "Cantidad", "Importe acordado", "Moneda", "Estado", "Correo del huésped",
            "Código de reserva", "Fecha y hora de confirmación"};
    private static final int[] WIDTHS = {19, 18, 19, 18, 32, 22, 12, 20, 11, 16, 38, 39, 31};

    private final HotelRepository hotels;
    private final JdbcTemplate jdbc;
    private final String summarySql;
    private final String exportSql;

    public ReservationReportService(HotelRepository hotels, JdbcTemplate jdbc,
                                    @Value("${spring.jpa.properties.hibernate.default_schema}") String schema) {
        this.hotels = hotels;
        this.jdbc = jdbc;
        var schemaIdentifier = "\"" + schema.replace("\"", "\"\"") + "\"";
        this.summarySql = SUMMARY.replace("{schema}", schemaIdentifier);
        this.exportSql = EXPORT.replace("{schema}", schemaIdentifier);
    }

    public ReservationReport summary(Long ownerId, LocalDate from, LocalDate to) {
        var period = Period.of(from, to);
        var hotel = hotels.findByOwnerId(ownerId).orElseThrow(ReservationReportService::noHotel);
        var dates = new ArrayList<DayCount>();
        var hours = new ArrayList<HourCount>();
        var weekdays = new ArrayList<WeekdayCount>();
        var rooms = new ArrayList<RoomCount>();
        var modes = new ArrayList<ModeCount>();
        jdbc.query(summarySql, statement -> {
            statement.setString(1, HOTEL_ZONE.getId());
            period.bind(statement, 2, hotel.getId());
        }, (RowCallbackHandler) row -> {
            var count = row.getLong("reservations");
            var date = row.getObject("arrival_date", LocalDate.class);
            var hour = row.getObject("arrival_hour", Integer.class);
            var weekday = row.getObject("weekday", Integer.class);
            var roomId = row.getObject("room_type_id", Long.class);
            if (date != null) dates.add(new DayCount(date, count));
            else if (hour != null) hours.add(new HourCount(hour, count));
            else if (weekday != null) weekdays.add(new WeekdayCount(weekday, count));
            else if (roomId != null) rooms.add(new RoomCount(roomId, row.getString("display_name"), count));
            else modes.add(new ModeCount(RateMode.valueOf(row.getString("mode")), count));
        });
        dates.sort(Comparator.comparing(DayCount::date));
        hours.sort(Comparator.comparingInt(HourCount::hour));
        weekdays.sort(Comparator.comparingInt(WeekdayCount::weekday));
        rooms.sort(Comparator.comparingLong(RoomCount::count).reversed()
                .thenComparing(RoomCount::name).thenComparingLong(RoomCount::roomTypeId));
        modes.sort(Comparator.comparing(ModeCount::mode));
        long total = dates.stream().mapToLong(DayCount::count).sum();
        return new ReservationReport(hotel.getName(), from, to, total, dates, hours, weekdays, rooms, modes);
    }

    public byte[] excel(Long ownerId, LocalDate from, LocalDate to) throws IOException {
        var period = Period.of(from, to);
        var hotel = hotels.findByOwnerId(ownerId).orElseThrow(ReservationReportService::noHotel);
        try (var workbook = new SXSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            workbook.setCompressTempFiles(true);
            var sheet = workbook.createSheet("Reservas");
            var dataFormat = workbook.createDataFormat();
            var dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(dataFormat.getFormat("dd/mm/yyyy"));
            var timeStyle = workbook.createCellStyle();
            timeStyle.setDataFormat(dataFormat.getFormat("hh:mm"));
            var timestampStyle = workbook.createCellStyle();
            timestampStyle.setDataFormat(dataFormat.getFormat("dd/mm/yyyy hh:mm"));
            var amountStyle = workbook.createCellStyle();
            amountStyle.setDataFormat(dataFormat.getFormat("#,##0.00"));
            var headingStyle = workbook.createCellStyle();
            var font = workbook.createFont();
            font.setBold(true);
            headingStyle.setFont(font);
            var header = sheet.createRow(0);
            for (int column = 0; column < HEADERS.length; column++) {
                var cell = header.createCell(column);
                cell.setCellValue(HEADERS[column]);
                cell.setCellStyle(headingStyle);
                sheet.setColumnWidth(column, WIDTHS[column] * 256);
            }
            sheet.createFreezePane(0, 1);
            jdbc.query(exportSql, statement -> {
                period.bind(statement, 1, hotel.getId());
                statement.setFetchSize(500);
            }, (RowCallbackHandler) source -> {
                int rowIndex = sheet.getLastRowNum() + 1;
                if (rowIndex >= SpreadsheetVersion.EXCEL2007.getMaxRows()) {
                    throw new ApiFailure(400, "Hay demasiadas reservas para una hoja de Excel. Selecciona un período más corto.");
                }
                var row = sheet.createRow(rowIndex);
                var arrival = localTime(source.getObject("starts_at", OffsetDateTime.class));
                var departure = localTime(source.getObject("ends_at", OffsetDateTime.class));
                dateAndTime(row, 0, arrival, dateStyle, timeStyle);
                dateAndTime(row, 2, departure, dateStyle, timeStyle);
                row.createCell(4).setCellValue(source.getString("room_name"));
                var mode = RateMode.valueOf(source.getString("mode"));
                row.createCell(5).setCellValue(switch (mode) {
                    case HOUR -> "Por hora";
                    case PACKAGE -> "Paquete de horas";
                    case NIGHT -> "Por noche";
                });
                row.createCell(6).setCellValue(source.getInt("quantity"));
                var amount = row.createCell(7);
                amount.setCellValue(source.getBigDecimal("total").doubleValue());
                amount.setCellStyle(amountStyle);
                row.createCell(8).setCellValue(source.getString("currency"));
                row.createCell(9).setCellValue("Confirmada");
                row.createCell(10).setCellValue(source.getString("guest_email"));
                row.createCell(11).setCellValue(source.getString("code"));
                var timestamp = row.createCell(12);
                timestamp.setCellValue(localTime(source.getObject("created_at", OffsetDateTime.class)));
                timestamp.setCellStyle(timestampStyle);
            });
            sheet.setAutoFilter(new CellRangeAddress(0, sheet.getLastRowNum(), 0, HEADERS.length - 1));
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private static LocalDateTime localTime(OffsetDateTime value) {
        return value.atZoneSameInstant(HOTEL_ZONE).toLocalDateTime();
    }

    private static void dateAndTime(Row row, int column, LocalDateTime value, CellStyle dateStyle, CellStyle timeStyle) {
        var date = row.createCell(column);
        date.setCellValue(value.toLocalDate());
        date.setCellStyle(dateStyle);
        var time = row.createCell(column + 1);
        time.setCellValue(value.toLocalTime().toSecondOfDay() / 86400.0);
        time.setCellStyle(timeStyle);
    }

    private static ApiFailure noHotel() {
        return new ApiFailure(404, "Hotel no encontrado.");
    }

    private record Period(OffsetDateTime start, OffsetDateTime until) {
        static Period of(LocalDate from, LocalDate to) {
            if (from.getYear() < 1900 || to.getYear() > 9999 || to.isBefore(from)) {
                throw ApiFailure.field("to", "Selecciona un rango de fechas válido.");
            }
            return new Period(from.atStartOfDay(HOTEL_ZONE).toOffsetDateTime(),
                    to.plusDays(1).atStartOfDay(HOTEL_ZONE).toOffsetDateTime());
        }

        void bind(PreparedStatement statement, int first, Long hotelId) throws SQLException {
            statement.setLong(first, hotelId);
            statement.setObject(first + 1, start);
            statement.setObject(first + 2, until);
        }
    }
}
