package br.com.bartzeit.identity.application;

import br.com.bartzeit.barbers.domain.Barber;
import br.com.bartzeit.barbers.infrastructure.BarberRepository;
import br.com.bartzeit.identity.domain.TenantUserPrincipal;
import br.com.bartzeit.identity.domain.UserRole;
import br.com.bartzeit.identity.infrastructure.UserRepository;
import br.com.bartzeit.shared.error.BusinessRuleException;
import br.com.bartzeit.shared.error.ConflictException;
import br.com.bartzeit.shared.error.ResourceNotFoundException;
import br.com.bartzeit.shared.tenant.TenantContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class TenantUserService {
    private final UserRepository userRepository;
    private final BarberRepository barberRepository;
    private final PasswordEncoder passwordEncoder;

    public TenantUserService(UserRepository userRepository, BarberRepository barberRepository,
                             PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.barberRepository = barberRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponse createStaff(TenantContext tenant, CreateStaffRequest request) {
        return createMember(tenant, new CreateMemberRequest(request.name(), request.email(), request.password(),
                UserRole.STAFF, null));
    }

    /**
     * Creates a STAFF or BARBER login. A BARBER account always has a barber profile: the given one,
     * or a new profile named after the person when none is given.
     */
    @Transactional
    public UserResponse createMember(TenantContext tenant, CreateMemberRequest request) {
        UserRole role = request.role() == null ? UserRole.STAFF : request.role();
        if (role == UserRole.OWNER) {
            throw new BusinessRuleException("ROLE_NOT_ALLOWED", "Additional owner accounts cannot be created.");
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("EMAIL_IN_USE", "The email is already registered.");
        }
        UUID barberId = request.barberId();
        if (barberId != null) {
            requireLinkableBarber(tenant, barberId, null);
        } else if (role == UserRole.BARBER) {
            Barber profile = new Barber(UUID.randomUUID(), tenant.barbershopId(), request.name().trim(), null, true);
            barberRepository.save(profile);
            barberId = profile.getId();
        }
        TenantUserPrincipal user = new TenantUserPrincipal(UUID.randomUUID(), tenant.barbershopId(),
                tenant.slug(), request.name().trim(), email, passwordEncoder.encode(request.password()),
                role, true, barberId);
        try {
            userRepository.save(user);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("EMAIL_IN_USE", "The email is already registered.");
        }
        return toResponse(user);
    }

    public List<UserResponse> listUsers(TenantContext tenant) {
        return userRepository.findAllByTenantId(tenant.barbershopId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public UserResponse updateStatus(TenantContext tenant, UUID actorId, UUID userId, boolean active) {
        TenantUserPrincipal user = requireUser(tenant, userId);
        if (user.id().equals(actorId) || user.role() == UserRole.OWNER) {
            throw new BusinessRuleException("CANNOT_CHANGE_OWNER", "The owner account cannot be deactivated here.");
        }
        userRepository.updateActive(userId, tenant.barbershopId(), active);
        return toResponse(requireUser(tenant, userId));
    }

    @Transactional
    public UserResponse updateBarberLink(TenantContext tenant, UUID userId, UUID barberId) {
        TenantUserPrincipal user = requireUser(tenant, userId);
        if (barberId == null && user.role() == UserRole.BARBER) {
            throw new BusinessRuleException("BARBER_REQUIRES_PROFILE", "Barber accounts must stay linked to a profile.");
        }
        if (barberId != null) {
            requireLinkableBarber(tenant, barberId, userId);
        }
        try {
            userRepository.updateBarberLink(userId, tenant.barbershopId(), barberId);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("BARBER_ALREADY_LINKED", "This barber profile is linked to another account.");
        }
        return toResponse(requireUser(tenant, userId));
    }

    private void requireLinkableBarber(TenantContext tenant, UUID barberId, UUID forUserId) {
        barberRepository.findByIdAndBarbershopId(barberId, tenant.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("Barber was not found in this tenant."));
        userRepository.findUserIdByBarberId(tenant.barbershopId(), barberId)
                .filter(linkedUserId -> !linkedUserId.equals(forUserId))
                .ifPresent(linkedUserId -> {
                    throw new ConflictException("BARBER_ALREADY_LINKED",
                            "This barber profile is linked to another account.");
                });
    }

    private TenantUserPrincipal requireUser(TenantContext tenant, UUID userId) {
        return userRepository.findByIdAndTenantId(userId, tenant.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("User was not found in this tenant."));
    }

    private UserResponse toResponse(TenantUserPrincipal user) {
        return new UserResponse(user.id(), user.name(), user.getUsername(), user.role(), user.isEnabled(),
                user.barberId());
    }

    public record CreateStaffRequest(String name, String email, String password) {
    }

    public record CreateMemberRequest(String name, String email, String password, UserRole role, UUID barberId) {
    }

    public record UserResponse(UUID id, String name, String email, UserRole role, boolean active, UUID barberId) {
    }
}
