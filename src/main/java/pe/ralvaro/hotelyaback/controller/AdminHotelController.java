package pe.ralvaro.hotelyaback.controller;

import java.util.List;

import org.springframework.web.bind.annotation.*;
import pe.ralvaro.hotelyaback.service.CatalogService;

import static pe.ralvaro.hotelyaback.dto.catalog.CatalogDtos.*;

@RestController
@RequestMapping("/api/admin/hotels")
public class AdminHotelController {
    private final CatalogService catalog;

    public AdminHotelController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<HotelSummary> list() {
        return catalog.list();
    }

    @GetMapping("/{id}")
    public HotelDetail detail(@PathVariable Long id) {
        return catalog.detail(id);
    }
}
