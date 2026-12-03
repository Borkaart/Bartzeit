package br.com.bartzeit.tenants.application;

import br.com.bartzeit.shared.error.BusinessRuleException;
import br.com.bartzeit.shared.error.ResourceNotFoundException;
import br.com.bartzeit.shared.tenant.TenantContext;
import br.com.bartzeit.tenants.domain.Barbershop;
import br.com.bartzeit.tenants.infrastructure.BarbershopRepository;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.util.UUID;

@Service
public class BarbershopService {
    private final BarbershopRepository barbershopRepository;

    public BarbershopService(BarbershopRepository barbershopRepository) {
        this.barbershopRepository = barbershopRepository;
    }

    public BarbershopResponse getCurrentTenant(TenantContext tenantContext) {
        return toResponse(getRequiredEntity(tenantContext));
    }

    public Barbershop getRequiredEntity(TenantContext tenantContext) {
        return barbershopRepository.findById(tenantContext.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("Tenant was not found."));
    }

    public BarbershopResponse updateSettings(TenantContext tenantContext, UpdateSettingsRequest request) {
        if (!request.closingTime().isAfter(request.openingTime())) {
            throw new BusinessRuleException("INVALID_BUSINESS_HOURS", "Closing time must be after opening time.");
        }
        Barbershop shop = getRequiredEntity(tenantContext);
        shop.setName(request.name().trim());
        shop.setCity(request.city().trim());
        shop.setAddress(request.address().trim());
        shop.setPhone(blankToNull(request.phone()));
        shop.setDescription(blankToNull(request.description()));
        shop.setOpeningTime(request.openingTime());
        shop.setClosingTime(request.closingTime());
        shop.setSlotIntervalMinutes(request.slotIntervalMinutes());
        shop.setPublicListing(request.publicListing());
        barbershopRepository.updateSettings(shop);
        return toResponse(shop);
    }

    public BarbershopResponse toResponse(Barbershop barbershop) {
        return new BarbershopResponse(
                barbershop.getId(),
                barbershop.getName(),
                barbershop.getSlug(),
                barbershop.getCity(),
                barbershop.getAddress(),
                barbershop.getPhone(),
                barbershop.isActive(),
                barbershop.getDescription(),
                barbershop.getOpeningTime(),
                barbershop.getClosingTime(),
                barbershop.getSlotIntervalMinutes(),
                barbershop.isPublicListing()
        );
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record UpdateSettingsRequest(String name, String city, String address, String phone, String description,
                                        LocalTime openingTime, LocalTime closingTime, int slotIntervalMinutes,
                                        boolean publicListing) {
    }

    public record BarbershopResponse(
            UUID id,
            String name,
            String slug,
            String city,
            String address,
            String phone,
            boolean active,
            String description,
            LocalTime openingTime,
            LocalTime closingTime,
            int slotIntervalMinutes,
            boolean publicListing
    ) {
    }
}
