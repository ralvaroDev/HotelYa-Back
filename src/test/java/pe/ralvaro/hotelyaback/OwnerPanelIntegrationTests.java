package pe.ralvaro.hotelyaback;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockCookie;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import jakarta.servlet.http.Cookie;
import com.jayway.jsonpath.JsonPath;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@Tag("integration")
@SpringBootTest(properties = {
        "spring.flyway.default-schema=hotelya_test", "spring.flyway.schemas=hotelya_test", "spring.flyway.placeholders.catalogSchema=hotelya_test",
        "spring.jpa.properties.hibernate.default_schema=hotelya_test",
        "owner.jwt.secret=hotelya-test-secret-not-for-production-123456789", "owner.upload-dir=${java.io.tmpdir}/hotelya-owner-test-uploads"
})
@AutoConfigureMockMvc
class OwnerPanelIntegrationTests {
    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    JwtEncoder encoder;
    @Autowired
    JwtDecoder decoder;

    record Session(String token, Cookie cookie) {
    }

    private Session session(MvcResult result) throws Exception {
        String cookie = result.getResponse().getHeaders("Set-Cookie").stream().filter(h -> h.startsWith("HOTELYA_REFRESH=")).findFirst().orElseThrow();
        return new Session(JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken"), MockCookie.parse(cookie));
    }

    private Session register(String email) throws Exception {
        return session(mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content("{\"email\":\"" + email + "\",\"password\":\"password123\"}")).andExpect(status().isCreated()).andReturn());
    }

    private final String hotel = """
            {"name":"Hotel de prueba","description":"Descripción","address":"Dirección de prueba","location":"Lima"}
            """;

    private void hotel(Session s) throws Exception {
        mvc.perform(post("/api/owner/hotel").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(hotel)).andExpect(status().isCreated());
    }

    @Test
    void ownerReportsUsePeruArrivalDatesAndExportEveryReservationInTheRange() throws Exception {
        var owner = register("report-owner@example.com");
        var other = register("other-report-owner@example.com");
        var guest = register("report-guest@example.com");
        hotel(owner);
        hotel(other);
        var ownerHotelId = jdbc.queryForObject("select id from hotelya_test.hotel where owner_id = ?", Long.class,
                Long.valueOf(decoder.decode(owner.token()).getSubject()));
        var otherHotelId = jdbc.queryForObject("select id from hotelya_test.hotel where owner_id = ?", Long.class,
                Long.valueOf(decoder.decode(other.token()).getSubject()));
        var guestId = Long.valueOf(decoder.decode(guest.token()).getSubject());
        var roomId = jdbc.queryForObject("""
                insert into hotelya_test.room_type (hotel_id, code, name, description, display_order)
                values (?, 'matrimonial', 'Matrimonial', 'Descripción', 0) returning id
                """, Long.class, ownerHotelId);
        for (int row = 0; row < 21; row++)
            reportReservation(guestId, ownerHotelId, roomId, "Nombre anterior", "HOUR", "2026-11-02T05:00:00Z", 1);
        reportReservation(guestId, ownerHotelId, -1L, "Temática retirada", "NIGHT", "2026-11-04T04:00:00Z", 13);
        reportReservation(guestId, ownerHotelId, roomId, "Nombre anterior", "PACKAGE", "2026-11-02T04:00:00Z", 3);
        reportReservation(guestId, ownerHotelId, roomId, "Nombre anterior", "HOUR", "2026-11-04T05:00:00Z", 1);
        reportReservation(guestId, otherHotelId, -2L, "Otro hotel", "HOUR", "2026-11-02T05:00:00Z", 1);

        String path = "/api/owner/hotel/reservations/";
        String range = "?from=2026-11-02&to=2026-11-03";
        mvc.perform(get(path + "report" + range))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(path + "export.xlsx" + range).header("Authorization", "Bearer " + guest.token()))
                .andExpect(status().isNotFound());
        mvc.perform(get(path + "report?from=2026-11-03&to=2026-11-02").header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(path + "report" + range).header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.byRoom[0].name").value("Otro hotel"));
        mvc.perform(get(path + "report" + range).header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(22))
                .andExpect(jsonPath("$.byDate[0].date").value("2026-11-02"))
                .andExpect(jsonPath("$.byDate[0].count").value(21))
                .andExpect(jsonPath("$.byDate[1].date").value("2026-11-03"))
                .andExpect(jsonPath("$.byHour[0].hour").value(0))
                .andExpect(jsonPath("$.byHour[1].hour").value(23))
                .andExpect(jsonPath("$.byWeekday[0].weekday").value(1))
                .andExpect(jsonPath("$.byWeekday[1].weekday").value(2))
                .andExpect(jsonPath("$.byRoom[0].name").value("Matrimonial"))
                .andExpect(jsonPath("$.byRoom[1].name").value("Temática retirada"))
                .andExpect(jsonPath("$.byMode[1].mode").value("NIGHT"))
                .andExpect(jsonPath("$.byMode[1].count").value(1));

        var response = mvc.perform(get(path + "export.xlsx" + range).header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"reservas-2026-11-02-2026-11-03.xlsx\""))
                .andReturn().getResponse();
        try (var excel = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals(1, excel.getNumberOfSheets());
            var sheet = excel.getSheet("Reservas");
            assertEquals(22, sheet.getLastRowNum());
            assertEquals("A1:M23", sheet.getCTWorksheet().getAutoFilter().getRef());
            assertEquals(LocalDate.of(2026, 11, 2), sheet.getRow(1).getCell(0).getLocalDateTimeCellValue().toLocalDate());
            assertEquals("Nombre anterior", sheet.getRow(1).getCell(4).getStringCellValue());
            assertEquals(25.50, sheet.getRow(1).getCell(7).getNumericCellValue());
            assertEquals("report-guest@example.com", sheet.getRow(1).getCell(10).getStringCellValue());
            assertEquals(LocalDate.of(2026, 11, 3), sheet.getRow(22).getCell(0).getLocalDateTimeCellValue().toLocalDate());
            assertEquals(LocalDate.of(2026, 11, 4), sheet.getRow(22).getCell(2).getLocalDateTimeCellValue().toLocalDate());
            assertEquals("Por noche", sheet.getRow(22).getCell(5).getStringCellValue());
        }
        var empty = mvc.perform(get(path + "export.xlsx?from=2026-11-01&to=2026-11-01")
                        .header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isOk()).andReturn().getResponse();
        try (var excel = new XSSFWorkbook(new ByteArrayInputStream(empty.getContentAsByteArray()))) {
            assertEquals(0, excel.getSheetAt(0).getLastRowNum());
        }
    }

    private void reportReservation(Long guest, Long hotel, Long room, String roomName, String mode, String start, int hours) {
        var arrival = OffsetDateTime.parse(start);
        jdbc.update("""
                insert into hotelya_test.reservation (code, request_id, account_id, hotel_id, room_type_id, hotel_name,
                    room_name, guest_email, mode, quantity, starts_at, ends_at, currency, total, created_at)
                values (?, ?, ?, ?, ?, 'Hotel de prueba', ?, 'report-guest@example.com', ?, 1, ?, ?, 'PEN', 25.50, ?)
                """, UUID.randomUUID(), UUID.randomUUID(), guest, hotel, room, roomName, mode, arrival,
                arrival.plusHours(hours), arrival.minusDays(1));
    }

    private final Map<String, String> photoScopes = new HashMap<>();

    private String room(String path, int available) {
        return """
                {"name":"Matrimonial","description":"Habitación de prueba","displayOrder":0,"totalUnits":3,"availableUnits":%d,
                "photoScope":"%s","photos":%s,"details":[{"kind":"FEATURE","text":"Cama matrimonial"}],
                "rates":[{"mode":"HOUR","amount":25,"currency":"PEN","packageHours":null,"additionalHourAmount":null,"simulated":false}]}
                """.formatted(available, photoScopes.getOrDefault(path, "room-" + UUID.randomUUID()), path == null ? "[]" : "[{\"path\":\"" + path + "\",\"altText\":\"Habitación\"}]");
    }

    private byte[] png() throws Exception {
        var stream = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", stream);
        return stream.toByteArray();
    }

    private MvcResult upload(Session s) throws Exception {
        String scope = "room-" + UUID.randomUUID();
        var result = mvc.perform(multipart("/api/owner/media").param("roomScope", scope).file(new MockMultipartFile("file", "foto.png", "image/png", png())).header("Authorization", "Bearer " + s.token())).andExpect(status().isCreated()).andReturn();
        photoScopes.put(JsonPath.read(result.getResponse().getContentAsString(), "$.path"), scope);
        return result;
    }

    @AfterEach
    void cleanIsolatedSchema() throws Exception {
        for (String id : jdbc.queryForList("select id::text from hotelya_test.media_file", String.class))
            Files.deleteIfExists(Path.of(System.getProperty("java.io.tmpdir"), "hotelya-owner-test-uploads", id));
        for (String table : List.of("reservation", "hotel_review", "stay_card", "media_file", "rate", "room_detail", "room_photo", "room_type", "hotel", "owner_session", "owner_account"))
            jdbc.update("delete from hotelya_test." + table);
    }

    @Test
    void webReservationsShareCapacityAcrossRatesAndHavePrivateReceipts() throws Exception {
        var owner = register("hotel-owner@example.com");
        var guest = register("guest@example.com");
        var other = register("other-owner@example.com");
        hotel(owner);
        hotel(other);
        var hotelId = jdbc.queryForObject("select h.id from hotelya_test.hotel h join hotelya_test.owner_account a"
                + " on a.id = h.owner_id where a.email = 'hotel-owner@example.com'", Long.class);
        jdbc.update("""
                update hotelya_test.hotel set published = true, opening_time = '20:00', closing_time = '03:00',
                    night_check_in = '22:00', night_check_out = '11:00' where id = ?
                """, hotelId);
        var roomId = jdbc.queryForObject("""
                insert into hotelya_test.room_type (hotel_id, code, name, description, display_order, total_units, available_units)
                values (?, 'matrimonial', 'Matrimonial', 'Descripción', 0, 5, 0) returning id
                """, Long.class, hotelId);
        jdbc.update("""
                insert into hotelya_test.rate (room_type_id, mode, amount, currency, simulated, package_hours, additional_hour_amount, discount_percent)
                values (?, 'HOUR', 25, 'PEN', false, null, null, 20), (?, 'PACKAGE', 60, 'PEN', false, 3, 20, null),
                       (?, 'NIGHT', 80, 'PEN', false, null, null, null)
                """, roomId, roomId, roomId);

        var zone = ZoneId.of("America/Lima");
        var day = LocalDate.now(zone).plusDays(1);
        var start = day.atTime(22, 0).atZone(zone).toInstant();
        var end = day.plusDays(1).atTime(1, 0).atZone(zone).toInstant();
        var availability = "/api/hotels/" + hotelId + "/room-types/" + roomId + "/availability";
        mvc.perform(get(availability).param("mode", "PACKAGE").param("quantity", "1").param("date", day.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.slots.length()").value(5))
                .andExpect(jsonPath("$.slots[3].startsAt").value(start.toString()))
                .andExpect(jsonPath("$.slots[3].endsAt").value(end.toString()));

        var payload = reservationPayload(hotelId, roomId, "PACKAGE", 1, start, end, 60);
        mvc.perform(post("/api/reservations").contentType("application/json").content(payload))
                .andExpect(status().isUnauthorized());
        reserve(guest, reservationPayload(hotelId, roomId, "PACKAGE", 1, start.plusSeconds(60), end, 60))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.startsAt").exists());
        reserve(guest, reservationPayload(hotelId, roomId, "PACKAGE", 1, start, end, 59))
                .andExpect(status().isConflict());

        var successes = new ArrayList<MvcResult>();
        var successfulPayload = new ArrayList<String>();
        try (var pool = Executors.newFixedThreadPool(6)) {
            var barrier = new CyclicBarrier(6);
            var bodies = new ArrayList<String>();
            var responses = new ArrayList<java.util.concurrent.Future<MvcResult>>();
            for (int i = 0; i < 6; i++) {
                var body = reservationPayload(hotelId, roomId, "PACKAGE", 1, start, end, 60);
                bodies.add(body);
                responses.add(pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return reserve(guest, body).andReturn();
                }));
            }
            int conflicts = 0;
            for (int i = 0; i < responses.size(); i++) {
                var result = responses.get(i).get(15, TimeUnit.SECONDS);
                if (result.getResponse().getStatus() == 409) ++conflicts;
                else {
                    assertEquals(201, result.getResponse().getStatus(), result.getResponse().getContentAsString());
                    successes.add(result);
                    successfulPayload.add(bodies.get(i));
                }
            }
            assertEquals(1, conflicts);
        }
        assertEquals(5, successes.size());
        String code = JsonPath.read(successes.getFirst().getResponse().getContentAsString(), "$.code");
        reserve(guest, successfulPayload.getFirst()).andExpect(status().isCreated()).andExpect(jsonPath("$.code").value(code));

        mvc.perform(get(availability).param("mode", "NIGHT").param("quantity", "1").param("date", day.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[0].endsAt").value(day.plusDays(1).atTime(11, 0).atZone(zone).toInstant().toString()))
                .andExpect(jsonPath("$.slots[0].available").value(false));
        reserve(guest, reservationPayload(hotelId, roomId, "HOUR", 1, end, end.plusSeconds(3600), 20))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/reservations").header("Authorization", "Bearer " + guest.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(6));
        mvc.perform(get("/api/owner/hotel/reservations").header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(6))
                .andExpect(jsonPath("$.items[0].guestEmail").value("guest@example.com"));
        mvc.perform(get("/api/owner/hotel/reservations").header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/owner/hotel/reservations").header("Authorization", "Bearer " + guest.token()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/reservations/" + code).header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound());

        jdbc.update("update hotelya_test.room_type set name = 'Otro nombre' where id = ?", roomId);
        jdbc.update("update hotelya_test.rate set amount = 75 where room_type_id = ? and mode = 'PACKAGE'", roomId);
        mvc.perform(get("/api/reservations/" + code).header("Authorization", "Bearer " + guest.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roomName").value("Matrimonial"))
                .andExpect(jsonPath("$.total").value(60)).andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    private ResultActions reserve(Session session, String body) throws Exception {
        return mvc.perform(post("/api/reservations").header("Authorization", "Bearer " + session.token())
                .contentType("application/json").content(body));
    }

    private static String reservationPayload(Long hotelId, Long roomId, String mode, int duration,
                                             Instant start, Instant end, int total) {
        return """
                {"hotelId":%d,"roomTypeId":%d,"mode":"%s","quantity":%d,"startsAt":"%s","endsAt":"%s",
                "total":%d,"currency":"PEN","requestId":"%s"}
                """.formatted(hotelId, roomId, mode, duration, start, end, total, UUID.randomUUID());
    }

    @Test
    void publishedHotelReviewsArePublicPaginatedAndUniquePerAccount() throws Exception {
        var session = register("reviewer@example.com");
        var token = "Bearer " + session.token();
        var hotelId = reviewHotel("opiniones", true);
        var draftId = reviewHotel("borrador-opiniones", false);
        var roomId = reviewRoom(hotelId);
        var foreignRoomId = reviewRoom(draftId);
        var url = "/api/hotels/" + hotelId + "/reviews";
        var draftUrl = "/api/hotels/" + draftId + "/reviews";
        var payload = reviewPayload(roomId);

        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get(url + "/me")).andExpect(status().isUnauthorized());
        mvc.perform(get(url + "/me").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.reviewed").value(false));
        mvc.perform(post(url).contentType("application/json").content(payload))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(url).header("Authorization", token).contentType("application/json").content(reviewPayload(foreignRoomId)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.roomTypeId").exists());
        mvc.perform(get(draftUrl)).andExpect(status().isNotFound());
        mvc.perform(post(draftUrl).header("Authorization", token).contentType("application/json").content(reviewPayload(foreignRoomId)))
                .andExpect(status().isNotFound());

        try (var pool = Executors.newFixedThreadPool(2)) {
            var start = new CyclicBarrier(2);
            java.util.concurrent.Callable<Integer> publish = () -> {
                start.await(10, TimeUnit.SECONDS);
                return mvc.perform(post(url).header("Authorization", token).contentType("application/json").content(payload))
                        .andReturn().getResponse().getStatus();
            };
            var first = pool.submit(publish);
            var second = pool.submit(publish);
            assertEquals(Set.of(201, 409), Set.copyOf(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS))));
        }
        mvc.perform(get(url + "/me").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewed").value(true));

        jdbc.update("delete from hotelya_test.room_type where id = ?", roomId);
        for (int i = 1; i <= 6; i++) {
            var userId = jdbc.queryForObject("""
                    insert into hotelya_test.owner_account (email, password_hash, created_at)
                    values (?, 'unused-for-fixture', now()) returning id
                    """, Long.class, "review-" + i + "@example.com");
            jdbc.update("""
                    insert into hotelya_test.hotel_review (hotel_id, owner_id, room_type_name, comment, created_at)
                    values (?, ?, 'Temática', ?, '2000-01-01 00:00:00+00')
                    """, hotelId, userId, "Opinión " + i);
        }
        var first = mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].roomTypeName").value("Matrimonial"))
                .andExpect(jsonPath("$.items[0].comment").value("Muy cómoda."))
                .andExpect(jsonPath("$.items[0].ownerId").doesNotExist())
                .andExpect(jsonPath("$.items[1].comment").value("Opinión 6"))
                .andExpect(jsonPath("$.items[2].comment").value("Opinión 5")).andReturn();
        String cursor = JsonPath.read(first.getResponse().getContentAsString(), "$.nextCursor");
        var second = mvc.perform(get(url).param("before", cursor)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].comment").value("Opinión 4"))
                .andExpect(jsonPath("$.items[2].comment").value("Opinión 2")).andReturn();
        String next = JsonPath.read(second.getResponse().getContentAsString(), "$.nextCursor");
        mvc.perform(get(url).param("before", next)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].comment").value("Opinión 1"))
                .andExpect(jsonPath("$.nextCursor").isEmpty());
        mvc.perform(get(url).param("before", "inválido")).andExpect(status().isBadRequest());
    }

    private Long reviewHotel(String code, boolean published) {
        return jdbc.queryForObject("""
                insert into hotelya_test.hotel (code, name, description, address, location, published)
                values (?, 'Hotel', 'Descripción', 'Dirección', 'Lima', ?) returning id
                """, Long.class, code, published);
    }

    private Long reviewRoom(Long hotelId) {
        return jdbc.queryForObject("""
                insert into hotelya_test.room_type (hotel_id, code, name, description, display_order)
                values (?, 'matrimonial', 'Matrimonial', 'Descripción', 0) returning id
                """, Long.class, hotelId);
    }

    private String reviewPayload(Long roomId) {
        return """
                {"roomTypeId": %d, "comment": "  Muy cómoda.  "}
                """.formatted(roomId);
    }

    @Test
    void rateDiscountsValidateBoundsPersistAndClearWithoutChangingTheBaseRate() throws Exception {
        var owner = register("offers@example.com");
        hotel(owner);
        var token = "Bearer " + owner.token();
        var baseRoom = room(null, 2).strip();
        var saveUrl = "/api/owner/hotel/room-types";
        var result = mvc.perform(post(saveUrl).header("Authorization", token).contentType("application/json")
                        .content(withDiscounts(baseRoom, "{\"HOUR\":5}")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.detail.roomTypes[0].rates[0].amount").value(25))
                .andExpect(jsonPath("$.detail.roomTypes[0].rates[0].effectiveAmount").value(23.75)).andReturn();
        Number hotelId = JsonPath.read(result.getResponse().getContentAsString(), "$.detail.id");
        Number roomId = JsonPath.read(result.getResponse().getContentAsString(), "$.detail.roomTypes[0].id");
        var url = saveUrl + "/" + roomId;
        var update = baseRoom.replaceFirst(",\\s*\"photoScope\":\"[^\"]+\"", "");

        for (String rejected : List.of("4", "96", "5.5", "null")) {
            mvc.perform(put(url).header("Authorization", token).contentType("application/json")
                            .content(withDiscounts(update, "{\"HOUR\":" + rejected + "}")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields['rates.0.discountPercent']").exists());
        }
        mvc.perform(put(url).header("Authorization", token).contentType("application/json")
                        .content(withDiscounts(update, "{\"NIGHT\":30}")))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url).header("Authorization", token).contentType("application/json").content(update))
                .andExpect(status().isOk()).andExpect(jsonPath("$.detail.roomTypes[0].rates[0].discountPercent").value(5));
        mvc.perform(put(url).header("Authorization", token).contentType("application/json")
                        .content(withDiscounts(update, "{\"HOUR\":95}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.detail.roomTypes[0].rates[0].effectiveAmount").value(1.25));

        jdbc.update("update hotelya_test.hotel set published = true where id = ?", hotelId);
        mvc.perform(get("/api/hotels/" + hotelId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.roomTypes[0].rates[0].discountPercent").value(95));
        mvc.perform(put(url).header("Authorization", token).contentType("application/json")
                        .content(withDiscounts(update, "{}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.detail.roomTypes[0].rates[0].discountPercent").isEmpty())
                .andExpect(jsonPath("$.detail.roomTypes[0].rates[0].effectiveAmount").value(25));
    }

    private static String withDiscounts(String room, String discounts) {
        return room.substring(0, room.length() - 1) + ",\"rateDiscounts\":" + discounts + "}";
    }

    @Test
    void csrfAndUnauthorizedAccessAreRejected() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content("{}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/owner/hotel")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void duplicateWrongPasswordAndNormalizedEmail() throws Exception {
        var s = register("Owner@Example.com");
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + s.token())).andExpect(jsonPath("$.email").value("owner@example.com"));
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content("{\"email\":\"owner@example.com\",\"password\":\"password123\"}")).andExpect(status().isConflict()).andExpect(jsonPath("$.fields.email").exists());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json").content("{\"email\":\"owner@example.com\",\"password\":\"wrong\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json").content("{\"email\":\"owner@example.com\",\"password\":\"password123\"}")).andExpect(status().isOk());
        assertFalse(jdbc.queryForObject("select password_hash from hotelya_test.owner_account", String.class).contains("password123"));
    }

    @Test
    void refreshRotatesReplayRevokesAndLogoutInvalidatesAccess() throws Exception {
        var s = register("owner@example.com");
        var rotated = session(mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(s.cookie())).andExpect(status().isOk()).andReturn());
        assertNotEquals(s.cookie().getValue(), rotated.cookie().getValue());
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(s.cookie())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + rotated.token())).andExpect(status().isUnauthorized());
        var next = session(mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json").content("{\"email\":\"owner@example.com\",\"password\":\"password123\"}")).andExpect(status().isOk()).andReturn());
        mvc.perform(post("/api/auth/logout").with(csrf()).cookie(next.cookie())).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + next.token())).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredJwtAndRefreshAreRejected() throws Exception {
        var s = register("owner@example.com");
        var original = decoder.decode(s.token());
        var claims = JwtClaimsSet.builder().issuer("hotelya").subject(original.getSubject()).audience(List.of("hotelya-owner")).claim("sid", original.getClaimAsString("sid")).issuedAt(Instant.now().minusSeconds(3600)).expiresAt(Instant.now().minusSeconds(1800)).build();
        var token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        jdbc.update("update hotelya_test.owner_session set expires_at=now()-interval '1 day'");
        mvc.perform(post("/api/auth/refresh").with(csrf()).cookie(s.cookie())).andExpect(status().isUnauthorized());
    }

    @Test
    void ownerCannotUseAnotherOwnersRoomOrFiles() throws Exception {
        var a = register("a@example.com");
        hotel(a);
        var uploaded = upload(a);
        String path = JsonPath.read(uploaded.getResponse().getContentAsString(), "$.path"), mediaId = JsonPath.read(uploaded.getResponse().getContentAsString(), "$.id");
        var saved = mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + a.token()).contentType("application/json").content(room(path, 2))).andExpect(status().isCreated()).andReturn();
        Number id = JsonPath.read(saved.getResponse().getContentAsString(), "$.detail.roomTypes[0].id");
        var b = register("b@example.com");
        hotel(b);
        mvc.perform(put("/api/owner/hotel/room-types/" + id).header("Authorization", "Bearer " + b.token()).contentType("application/json").content(room(null, 1))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/owner/hotel/room-types/" + id).header("Authorization", "Bearer " + b.token())).andExpect(status().isNotFound());
        mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + b.token()).contentType("application/json").content(room(path, 1))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/owner/media/" + mediaId).header("Authorization", "Bearer " + b.token())).andExpect(status().isNotFound());
        mvc.perform(get(path)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/owner/media/" + mediaId).header("Authorization", "Bearer " + b.token())).andExpect(status().isNotFound());
    }

    @Test
    void fullDraftPublicationEditingHidingAndDeletionFlow() throws Exception {
        var s = register("owner@example.com");
        hotel(s);
        mvc.perform(get("/api/hotels")).andExpect(content().json("[]"));
        mvc.perform(put("/api/owner/hotel/publication").header("Authorization", "Bearer " + s.token()).contentType("application/json").content("{\"published\":true}")).andExpect(status().isConflict());
        var uploaded = upload(s);
        String path = JsonPath.read(uploaded.getResponse().getContentAsString(), "$.path"), mediaId = JsonPath.read(uploaded.getResponse().getContentAsString(), "$.id");
        mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(room(path, 4))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.availableUnits").exists());
        var saved = mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(room(path, 2))).andExpect(status().isCreated()).andReturn();
        Number roomId = JsonPath.read(saved.getResponse().getContentAsString(), "$.detail.roomTypes[0].id"), hotelId = JsonPath.read(saved.getResponse().getContentAsString(), "$.detail.id");
        mvc.perform(put("/api/owner/hotel/stay-cards").header("Authorization", "Bearer " + s.token()).contentType("application/json").content("[{\"title\":\"Ven a descansar\",\"description\":\"Te esperamos\"}]")).andExpect(status().isOk());
        mvc.perform(put("/api/owner/hotel/publication").header("Authorization", "Bearer " + s.token()).contentType("application/json").content("{\"published\":true}")).andExpect(status().isOk());
        mvc.perform(get("/api/hotels/" + hotelId)).andExpect(status().isOk()).andExpect(jsonPath("$.roomTypes[0].availableUnits").value(2)).andExpect(jsonPath("$.stayCards[0].title").value("Ven a descansar"));
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(delete("/api/owner/hotel/room-types/" + roomId).header("Authorization", "Bearer " + s.token())).andExpect(status().isConflict());
        mvc.perform(get("/api/hotels/" + hotelId)).andExpect(jsonPath("$.roomTypes.length()").value(1));
        mvc.perform(put("/api/owner/hotel/room-types/" + roomId).header("Authorization", "Bearer " + s.token()).contentType("application/json").content(room(path, 1))).andExpect(status().isOk());
        mvc.perform(delete("/api/owner/media/" + mediaId).header("Authorization", "Bearer " + s.token())).andExpect(status().isConflict());
        mvc.perform(put("/api/owner/hotel/publication").header("Authorization", "Bearer " + s.token()).contentType("application/json").content("{\"published\":false}")).andExpect(status().isOk());
        mvc.perform(get("/api/hotels/" + hotelId)).andExpect(status().isNotFound());
        mvc.perform(get(path)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/owner/hotel/room-types/" + roomId).header("Authorization", "Bearer " + s.token())).andExpect(status().isOk());
        mvc.perform(delete("/api/owner/media/" + mediaId).header("Authorization", "Bearer " + s.token())).andExpect(status().isNoContent());
        assertFalse(Files.exists(Path.of(System.getProperty("java.io.tmpdir"), "hotelya-owner-test-uploads", mediaId)));
    }

    @Test
    void stayCardsAreOrderedReplacedAndIsolatedBetweenOwners() throws Exception {
        var a = register("cards-a@example.com");
        hotel(a);
        var b = register("cards-b@example.com");
        hotel(b);
        mvc.perform(put("/api/owner/hotel/stay-cards").header("Authorization", "Bearer " + a.token())
                        .contentType("application/json").content("""
                                [{"title":"Primera","description":"Uno"},{"title":"Segunda","description":"Dos"}]
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.detail.stayCards[0].title").value("Primera"))
                .andExpect(jsonPath("$.detail.stayCards[1].title").value("Segunda"));
        mvc.perform(put("/api/owner/hotel/stay-cards").header("Authorization", "Bearer " + b.token())
                        .contentType("application/json").content("""
                                [{"title":"Otro hotel","description":"Privado"}]
                                """))
                .andExpect(status().isOk());
        mvc.perform(put("/api/owner/hotel/stay-cards").header("Authorization", "Bearer " + a.token())
                        .contentType("application/json").content("""
                                [{"title":"Reemplazo","description":"Nuevo"}]
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.detail.stayCards.length()").value(1))
                .andExpect(jsonPath("$.detail.stayCards[0].title").value("Reemplazo"));
        mvc.perform(put("/api/owner/hotel/stay-cards").header("Authorization", "Bearer " + a.token())
                        .contentType("application/json").content("[]"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.detail.stayCards").isEmpty());
        mvc.perform(get("/api/owner/hotel").header("Authorization", "Bearer " + b.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.detail.stayCards.length()").value(1))
                .andExpect(jsonPath("$.detail.stayCards[0].title").value("Otro hotel"));
    }

    @Test
    void legacyPublishedHotelCanSaveInformationAndConfigureRoomsProgressively() throws Exception {
        var s = register("legacy@example.com");
        hotel(s);
        String path = JsonPath.read(upload(s).getResponse().getContentAsString(), "$.path");
        for (int i = 0; i < 3; i++)
            mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(room(i == 0 ? path : JsonPath.read(upload(s).getResponse().getContentAsString(), "$.path"), 2))).andExpect(status().isCreated());
        Long id = jdbc.queryForObject("select id from hotelya_test.hotel", Long.class);
        jdbc.update("update hotelya_test.hotel set published=true where id=?", id);
        jdbc.update("update hotelya_test.room_type set total_units=null, available_units=null where hotel_id=?", id);
        String information = hotel.replace("Hotel de prueba", "Hotel actualizado").replace("}", ",\"mapUrl\":\"https://maps.app.goo.gl/example\",\"openingTime\":\"20:00\",\"closingTime\":\"06:00\",\"hasParking\":true}");
        mvc.perform(put("/api/owner/hotel").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(information)).andExpect(status().isOk()).andExpect(jsonPath("$.published").value(true)).andExpect(jsonPath("$.detail.roomTypes.length()").value(3));
        mvc.perform(get("/api/hotels/" + id)).andExpect(jsonPath("$.name").value("Hotel actualizado")).andExpect(jsonPath("$.mapUrl").value("https://maps.app.goo.gl/example")).andExpect(jsonPath("$.openingHours").value("20:00 – 06:00 (día siguiente)")).andExpect(jsonPath("$.hasParking").value(true));
        mvc.perform(put("/api/owner/hotel/stay-cards").header("Authorization", "Bearer " + s.token()).contentType("application/json").content("[]")).andExpect(status().isOk());
        Long roomId = jdbc.queryForObject("select min(id) from hotelya_test.room_type where hotel_id=?", Long.class, id);
        mvc.perform(put("/api/owner/hotel/room-types/" + roomId).header("Authorization", "Bearer " + s.token()).contentType("application/json").content(room(path, 1))).andExpect(status().isOk()).andExpect(jsonPath("$.published").value(true));
        mvc.perform(delete("/api/owner/hotel/room-types/" + roomId).header("Authorization", "Bearer " + s.token())).andExpect(status().isConflict());
    }

    @Test
    void onePeruvianPhoneIsPersistedAndInvalidNumbersAreRejected() throws Exception {
        var s = register("phone@example.com");
        hotel(s);
        String url = "/api/owner/hotel";
        for (String invalid : List.of("+51987abc321", "+34987654321", "987654321", "+51 987 654 321", "+519876543", "+5117557324", "+519876543210")) {
            mvc.perform(put(url).header("Authorization", "Bearer " + s.token()).contentType("application/json")
                            .content(hotel.replace("}", ",\"phone\":\"" + invalid + "\"}")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.phone").exists());
        }
        for (String number : List.of("+51987654321", "+51912345678")) {
            mvc.perform(put(url).header("Authorization", "Bearer " + s.token()).contentType("application/json")
                            .content(hotel.replace("}", ",\"phone\":\"" + number + "\"}")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.detail.phone").value(number))
                    .andExpect(jsonPath("$.detail.whatsapp").doesNotExist());
            mvc.perform(get(url).header("Authorization", "Bearer " + s.token()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.detail.phone").value(number));
            assertEquals(number, jdbc.queryForObject("select phone from hotelya_test.hotel", String.class));
        }
        mvc.perform(put(url).header("Authorization", "Bearer " + s.token()).contentType("application/json").content(hotel))
                .andExpect(status().isOk()).andExpect(jsonPath("$.detail.phone").doesNotExist())
                .andExpect(jsonPath("$.detail.whatsapp").doesNotExist());
    }

    @Test
    void locationAndHoursAreValidatedAndCanBeCleared() throws Exception {
        var s = register("hours@example.com");
        hotel(s);
        for (String invalid : List.of("javascript:alert(1)", "http://example.com", "https://user:pass@example.com")) {
            mvc.perform(put("/api/owner/hotel").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(hotel.replace("}", ",\"mapUrl\":\"" + invalid + "\"}"))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.mapUrl").exists());
        }
        mvc.perform(put("/api/owner/hotel").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(hotel.replace("}", ",\"openingTime\":\"09:00\"}"))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.closingTime").exists());
        mvc.perform(put("/api/owner/hotel").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(hotel.replace("}", ",\"openingTime\":\"00:00\",\"closingTime\":\"00:00\",\"hasParking\":false}"))).andExpect(status().isOk()).andExpect(jsonPath("$.detail.openingHours").value("24 horas")).andExpect(jsonPath("$.detail.hasParking").value(false));
        mvc.perform(put("/api/owner/hotel").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(hotel)).andExpect(status().isOk()).andExpect(jsonPath("$.detail.openingTime").doesNotExist()).andExpect(jsonPath("$.detail.closingTime").doesNotExist()).andExpect(jsonPath("$.detail.openingHours").doesNotExist());
    }

    @Test
    void roomPhotosCannotBeReusedByAnotherRoomOrHotelIdentity() throws Exception {
        var s = register("photos@example.com");
        hotel(s);
        String path = JsonPath.read(upload(s).getResponse().getContentAsString(), "$.path");
        var saved = mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(room(path, 1))).andExpect(status().isCreated()).andExpect(jsonPath("$.detail.roomTypes[0].photos[0].altText").value("Habitación Matrimonial")).andReturn();
        Number id = JsonPath.read(saved.getResponse().getContentAsString(), "$.detail.roomTypes[0].id");
        String other = room(path, 1).replace(photoScopes.get(path), "room-" + UUID.randomUUID());
        mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(other)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields['photos.0.path']").exists());
        mvc.perform(put("/api/owner/hotel").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(hotel.replace("}", ",\"logoPath\":\"" + path + "\"}"))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/owner/media").header("Authorization", "Bearer " + s.token())).andExpect(content().json("[]"));
        String removed = room(path, 1).replace("[{\"path\":\"" + path + "\",\"altText\":\"Habitación\"}]", "[]");
        mvc.perform(put("/api/owner/hotel/room-types/" + id).header("Authorization", "Bearer " + s.token()).contentType("application/json").content(removed)).andExpect(status().isOk());
        mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(other)).andExpect(status().isBadRequest());
    }

    @Test
    void ratesAreRealInSolesAndHaveOneEntryPerMode() throws Exception {
        var s = register("rates@example.com");
        hotel(s);
        String base = """
                {"name":"Suite","description":"Suite de prueba","displayOrder":0,"totalUnits":2,"availableUnits":1,"photos":[],"details":[],"rates":%s}
                """;
        String hour = "{\"mode\":\"HOUR\",\"amount\":25,\"simulated\":true}";
        String pack = "{\"mode\":\"PACKAGE\",\"amount\":60,\"packageHours\":3}";
        String night = "{\"mode\":\"NIGHT\",\"amount\":120}";
        mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(base.formatted("[" + hour + "," + hour + "]"))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields['rates.1.mode']").exists());
        mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(base.formatted("[" + pack + "," + pack.replace("\"packageHours\":3", "\"packageHours\":6") + "]"))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(base.formatted("[{\"mode\":\"HOUR\",\"amount\":25,\"currency\":\"USD\"}]"))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields['rates.0.currency']").exists());
        var saved = mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(base.formatted("[" + hour + "," + pack + "," + night + "]"))).andExpect(status().isCreated()).andExpect(jsonPath("$.detail.roomTypes[0].rates.length()").value(3)).andExpect(jsonPath("$.detail.roomTypes[0].rates[0].currency").value("PEN")).andExpect(jsonPath("$.detail.roomTypes[0].rates[0].simulated").value(false)).andReturn();
        Number id = JsonPath.read(saved.getResponse().getContentAsString(), "$.detail.roomTypes[0].id");
        mvc.perform(put("/api/owner/hotel/room-types/" + id).header("Authorization", "Bearer " + s.token()).contentType("application/json").content(base.formatted("[" + pack + "," + night + "]"))).andExpect(status().isOk()).andExpect(jsonPath("$.detail.roomTypes[0].rates.length()").value(2));
    }

    @Test
    void fakeUploadsAndInvalidRatesAreRejected() throws Exception {
        var s = register("owner@example.com");
        hotel(s);
        mvc.perform(multipart("/api/owner/media").file(new MockMultipartFile("file", "fake.png", "image/png", "<script>bad</script>".getBytes())).header("Authorization", "Bearer " + s.token())).andExpect(status().isBadRequest());
        byte[] oversized = new byte[10 * 1024 * 1024 + 1];
        byte[] valid = png();
        System.arraycopy(valid, 0, oversized, 0, valid.length);
        mvc.perform(multipart("/api/owner/media").file(new MockMultipartFile("file", "large.png", "image/png", oversized)).header("Authorization", "Bearer " + s.token())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.file").exists());
        mvc.perform(post("/api/owner/hotel/room-types").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(room(null, 1).replace("\"amount\":25", "\"amount\":-1"))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields['rates.0.amount']").exists());
        mvc.perform(post("/api/owner/hotel").header("Authorization", "Bearer " + s.token()).contentType("application/json").content(hotel)).andExpect(status().isConflict());
    }
    @Test
    void beanValidationReportsNestedPathsAndRegistrationByteLimits() throws Exception {
        var s = register("validation@example.com");
        hotel(s);
        mvc.perform(post("/api/owner/hotel/room-types")
                .header("Authorization", "Bearer " + s.token()).contentType("application/json")
                .content("""
                        {"name":"Suite","description":"Descripción","displayOrder":0,"totalUnits":3,"availableUnits":1,
                         "rates":[{"mode":"HOUR","amount":0.001}]}
                        """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields['rates.0.amount']").exists());
        mvc.perform(put("/api/owner/hotel/stay-cards")
                .header("Authorization", "Bearer " + s.token()).contentType("application/json")
                .content("[{\"title\":\"\",\"description\":\"Descripción\"}]"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields['stayCards.0.title']").exists());
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json")
                .content("{\"email\":\"bytes@example.com\",\"password\":\"" + "é".repeat(37) + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.password").exists());
    }

}
