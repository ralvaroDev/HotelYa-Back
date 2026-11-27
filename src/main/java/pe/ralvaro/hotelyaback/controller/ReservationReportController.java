package pe.ralvaro.hotelyaback.controller;

import java.io.IOException;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.ralvaro.hotelyaback.dto.response.ReservationReport;
import pe.ralvaro.hotelyaback.service.ReservationReportService;

@RestController
@RequestMapping("/api/owner/hotel/reservations")
public class ReservationReportController {
    private final ReservationReportService reports;

    public ReservationReportController(ReservationReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/report")
    public ResponseEntity<ReservationReport> report(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(reports.summary(Long.valueOf(jwt.getSubject()), from, to));
    }

    @GetMapping("/export.xlsx")
    public ResponseEntity<byte[]> excel(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) throws IOException {
        var excel = reports.excel(Long.valueOf(jwt.getSubject()), from, to);
        var disposition = ContentDisposition.attachment().filename("reservas-" + from + "-" + to + ".xlsx");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.build().toString()).body(excel);
    }
}
