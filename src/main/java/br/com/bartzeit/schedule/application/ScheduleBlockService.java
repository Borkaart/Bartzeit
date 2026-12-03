package br.com.bartzeit.schedule.application;

import br.com.bartzeit.appointments.infrastructure.AppointmentRepository;
import br.com.bartzeit.barbers.infrastructure.BarberRepository;
import br.com.bartzeit.schedule.domain.ScheduleBlock;
import br.com.bartzeit.schedule.infrastructure.ScheduleBlockRepository;
import br.com.bartzeit.shared.error.BusinessRuleException;
import br.com.bartzeit.shared.error.ConflictException;
import br.com.bartzeit.shared.error.ResourceNotFoundException;
import br.com.bartzeit.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class ScheduleBlockService {
    private static final Duration MAX_BLOCK_LENGTH = Duration.ofDays(31);
    private static final Duration MAX_RANGE = Duration.ofDays(92);

    private final ScheduleBlockRepository blockRepository;
    private final BarberRepository barberRepository;
    private final AppointmentRepository appointmentRepository;

    public ScheduleBlockService(ScheduleBlockRepository blockRepository, BarberRepository barberRepository,
                                AppointmentRepository appointmentRepository) {
        this.blockRepository = blockRepository;
        this.barberRepository = barberRepository;
        this.appointmentRepository = appointmentRepository;
    }

    /**
     * Blocks a period in a barber's schedule. The barber row is locked so a block and a booking
     * for the same barber cannot be created concurrently; existing bookings must be moved first.
     */
    @Transactional
    public BlockResponse create(TenantContext tenant, UUID barberId, CreateBlockRequest request) {
        if (!request.endsAt().isAfter(request.startsAt())) {
            throw new BusinessRuleException("INVALID_PERIOD", "The block must end after it starts.");
        }
        if (Duration.between(request.startsAt(), request.endsAt()).compareTo(MAX_BLOCK_LENGTH) > 0) {
            throw new BusinessRuleException("INVALID_PERIOD", "A block can last at most 31 days.");
        }
        if (!request.endsAt().isAfter(LocalDateTime.now())) {
            throw new BusinessRuleException("INVALID_PERIOD", "Blocks must end in the future.");
        }
        barberRepository.lockByIdAndBarbershopId(barberId, tenant.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("Barber was not found in this tenant."));
        if (appointmentRepository.hasOverlap(tenant.barbershopId(), barberId, request.startsAt(), request.endsAt(), null)) {
            throw new ConflictException("APPOINTMENTS_IN_PERIOD",
                    "There are active appointments in this period. Reschedule or cancel them first.");
        }
        if (blockRepository.hasOverlap(tenant.barbershopId(), barberId, request.startsAt(), request.endsAt())) {
            throw new ConflictException("BLOCK_OVERLAP", "This period overlaps an existing block.");
        }
        String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().trim();
        ScheduleBlock block = blockRepository.insert(new ScheduleBlock(UUID.randomUUID(), tenant.barbershopId(),
                barberId, request.startsAt(), request.endsAt(), reason));
        return toResponse(block);
    }

    public List<BlockResponse> list(TenantContext tenant, UUID barberId, LocalDateTime from, LocalDateTime to) {
        barberRepository.findByIdAndBarbershopId(barberId, tenant.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("Barber was not found in this tenant."));
        LocalDateTime start = from == null ? LocalDateTime.now().toLocalDate().atStartOfDay() : from;
        LocalDateTime end = to == null ? start.plusDays(30) : to;
        if (!start.isBefore(end) || Duration.between(start, end).compareTo(MAX_RANGE) > 0) {
            throw new IllegalArgumentException("Invalid range.");
        }
        return blockRepository.findOverlappingForBarber(tenant.barbershopId(), barberId, start, end).stream()
                .map(this::toResponse).toList();
    }

    public void delete(TenantContext tenant, UUID barberId, UUID blockId) {
        ScheduleBlock block = blockRepository.findById(tenant.barbershopId(), blockId)
                .filter(found -> found.barberId().equals(barberId))
                .orElseThrow(() -> new ResourceNotFoundException("Block was not found."));
        blockRepository.delete(tenant.barbershopId(), block.id());
    }

    private BlockResponse toResponse(ScheduleBlock block) {
        return new BlockResponse(block.id(), block.barberId(), block.startsAt(), block.endsAt(), block.reason());
    }

    public record CreateBlockRequest(LocalDateTime startsAt, LocalDateTime endsAt, String reason) {
    }

    public record BlockResponse(UUID id, UUID barberId, LocalDateTime startsAt, LocalDateTime endsAt, String reason) {
    }
}
