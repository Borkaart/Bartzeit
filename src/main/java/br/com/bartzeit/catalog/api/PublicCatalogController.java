package br.com.bartzeit.catalog.api;

import br.com.bartzeit.catalog.application.PublicCatalogService;
import br.com.bartzeit.catalog.infrastructure.PublicCatalogQueries;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/public/barbershops")
public class PublicCatalogController {
    private final PublicCatalogService catalogService;

    public PublicCatalogController(PublicCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    public List<PublicCatalogQueries.ListedBarbershop> search(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return catalogService.search(q, page, size);
    }

    @GetMapping("/{slug}")
    public PublicCatalogService.BarbershopProfile getBarbershop(@PathVariable String slug) {
        return catalogService.getBarbershop(slug);
    }

    @GetMapping("/{slug}/services")
    public List<PublicCatalogService.PublicService> listServices(@PathVariable String slug) {
        return catalogService.listServices(slug);
    }

    @GetMapping("/{slug}/barbers")
    public List<PublicCatalogService.PublicBarber> listBarbers(@PathVariable String slug) {
        return catalogService.listBarbers(slug);
    }

    @GetMapping("/{slug}/availability")
    public List<PublicCatalogService.PublicAvailability> getAvailability(
            @PathVariable String slug,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam UUID serviceId,
            @RequestParam(required = false) UUID barberId) {
        return catalogService.getAvailability(slug, date, serviceId, barberId);
    }
}
