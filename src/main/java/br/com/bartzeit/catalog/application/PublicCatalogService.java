package br.com.bartzeit.catalog.application;

import br.com.bartzeit.appointments.application.AppointmentService;
import br.com.bartzeit.barbers.application.BarberService;
import br.com.bartzeit.catalog.infrastructure.PublicCatalogQueries;
import br.com.bartzeit.services.application.ServiceCatalogService;
import br.com.bartzeit.shared.error.ResourceNotFoundException;
import br.com.bartzeit.shared.tenant.TenantContext;
import br.com.bartzeit.shared.tenant.TenantResolver;
import br.com.bartzeit.tenants.domain.Barbershop;
import br.com.bartzeit.tenants.infrastructure.BarbershopRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Read-only marketplace data. Only information a barbershop would put on its shop window is exposed:
 * no customer data, no staff accounts, no internal tenant IDs, and availability only as free start times.
 * Unlisted barbershops do not appear in search but stay reachable by their slug link.
 */
@Service
public class PublicCatalogService {
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_AVAILABILITY_DAYS_AHEAD = 60;

    private final PublicCatalogQueries catalogQueries;
    private final BarbershopRepository barbershopRepository;
    private final ServiceCatalogService serviceCatalogService;
    private final BarberService barberService;
    private final AppointmentService appointmentService;
    private final TenantResolver tenantResolver;

    public PublicCatalogService(PublicCatalogQueries catalogQueries, BarbershopRepository barbershopRepository,
                                ServiceCatalogService serviceCatalogService, BarberService barberService,
                                AppointmentService appointmentService, TenantResolver tenantResolver) {
        this.catalogQueries = catalogQueries;
        this.barbershopRepository = barbershopRepository;
        this.serviceCatalogService = serviceCatalogService;
        this.barberService = barberService;
        this.appointmentService = appointmentService;
        this.tenantResolver = tenantResolver;
    }

    public List<PublicCatalogQueries.ListedBarbershop> search(String query, int page, int size) {
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        String safeQuery = query == null ? null : query.substring(0, Math.min(query.length(), 80));
        return catalogQueries.search(safeQuery, safeSize, safePage * safeSize);
    }

    public BarbershopProfile getBarbershop(String slug) {
        Barbershop shop = requireShop(slug);
        return new BarbershopProfile(shop.getSlug(), shop.getName(), shop.getCity(), shop.getAddress(),
                shop.getPhone(), shop.getDescription(), shop.getOpeningTime(), shop.getClosingTime());
    }

    public List<PublicService> listServices(String slug) {
        return serviceCatalogService.listServices(context(requireShop(slug))).stream()
                .map(service -> new PublicService(service.id(), service.name(), service.description(),
                        service.durationMinutes(), service.price()))
                .toList();
    }

    public List<PublicBarber> listBarbers(String slug) {
        return barberService.listBarbers(context(requireShop(slug))).stream()
                .map(barber -> new PublicBarber(barber.id(), barber.name(), barber.specialty()))
                .toList();
    }

    public List<PublicAvailability> getAvailability(String slug, LocalDate date, UUID serviceId, UUID barberId) {
        LocalDate today = LocalDate.now();
        if (date.isBefore(today) || date.isAfter(today.plusDays(MAX_AVAILABILITY_DAYS_AHEAD))) {
            return List.of();
        }
        return appointmentService.getAvailability(context(requireShop(slug)), date, serviceId, barberId).stream()
                .map(barber -> new PublicAvailability(barber.barberId(), barber.barberName(), barber.slots()))
                .toList();
    }

    private Barbershop requireShop(String slug) {
        return barbershopRepository.findBySlug(tenantResolver.resolve(slug))
                .filter(Barbershop::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Barbershop was not found."));
    }

    private static TenantContext context(Barbershop shop) {
        return new TenantContext(shop.getSlug(), shop.getId());
    }

    public record BarbershopProfile(String slug, String name, String city, String address, String phone,
                                    String description, LocalTime openingTime, LocalTime closingTime) {
    }

    public record PublicService(UUID id, String name, String description, int durationMinutes, BigDecimal price) {
    }

    public record PublicBarber(UUID id, String name, String specialty) {
    }

    public record PublicAvailability(UUID barberId, String barberName, List<LocalDateTime> slots) {
    }
}
