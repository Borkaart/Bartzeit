package br.com.bartzeit.identity.api;

import br.com.bartzeit.customerportal.application.CustomerAccountService;
import br.com.bartzeit.customerportal.domain.CustomerPrincipal;
import br.com.bartzeit.customerportal.infrastructure.CustomerAccountRepository;
import br.com.bartzeit.identity.domain.PasswordPolicy;
import br.com.bartzeit.identity.domain.TenantUserPrincipal;
import br.com.bartzeit.identity.domain.UserRole;
import br.com.bartzeit.identity.infrastructure.UserRepository;
import br.com.bartzeit.shared.security.SessionAuthenticator;
import br.com.bartzeit.tenants.domain.Barbershop;
import br.com.bartzeit.tenants.infrastructure.BarbershopRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {
    private final AuthenticationManager authenticationManager;
    private final SessionAuthenticator sessionAuthenticator;
    private final UserRepository userRepository;
    private final BarbershopRepository barbershopRepository;
    private final CustomerAccountRepository customerAccountRepository;

    public AuthenticationController(AuthenticationManager authenticationManager,
                                    SessionAuthenticator sessionAuthenticator,
                                    UserRepository userRepository,
                                    BarbershopRepository barbershopRepository,
                                    CustomerAccountRepository customerAccountRepository) {
        this.authenticationManager = authenticationManager;
        this.sessionAuthenticator = sessionAuthenticator;
        this.userRepository = userRepository;
        this.barbershopRepository = barbershopRepository;
        this.customerAccountRepository = customerAccountRepository;
    }

    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken csrfToken) {
        return new CsrfResponse(csrfToken.getHeaderName(), csrfToken.getToken());
    }

    /** Staff login (owner, front desk, barber). Customers use /api/customer/auth/login. */
    @PostMapping("/login")
    public UserResponse login(@Valid @RequestBody LoginRequest request,
                              HttpServletRequest servletRequest, HttpServletResponse servletResponse) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(
                        request.email().trim().toLowerCase(Locale.ROOT), request.password()));
        sessionAuthenticator.establish(authentication, servletRequest, servletResponse);
        return toResponse((TenantUserPrincipal) authentication.getPrincipal())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @GetMapping("/me")
    public UserResponse currentUser(@AuthenticationPrincipal TenantUserPrincipal principal) {
        return toResponse(principal).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    /**
     * Public bootstrap for the web app: tells which kind of account (if any) owns this session.
     * Data is re-read from the database so deactivated accounts read as anonymous.
     */
    @GetMapping("/session")
    public SessionResponse session(Authentication authentication) {
        Object principal = authentication == null ? null : authentication.getPrincipal();
        if (principal instanceof TenantUserPrincipal staff) {
            return toResponse(staff)
                    .map(user -> new SessionResponse(AccountType.STAFF, user, null))
                    .orElse(SessionResponse.ANONYMOUS);
        }
        if (principal instanceof CustomerPrincipal customer) {
            return customerAccountRepository.findById(customer.id())
                    .filter(CustomerPrincipal::isEnabled)
                    .map(account -> new SessionResponse(AccountType.CUSTOMER, null,
                            CustomerAccountService.toProfile(account)))
                    .orElse(SessionResponse.ANONYMOUS);
        }
        return SessionResponse.ANONYMOUS;
    }

    private Optional<UserResponse> toResponse(TenantUserPrincipal principal) {
        if (principal == null) {
            return Optional.empty();
        }
        return userRepository.findByIdAndTenantId(principal.id(), principal.tenantId())
                .filter(TenantUserPrincipal::isEnabled)
                .flatMap(user -> barbershopRepository.findById(user.tenantId())
                        .filter(Barbershop::isActive)
                        .map(shop -> new UserResponse(user.id(), user.tenantId(), user.tenantSlug(), shop.getName(),
                                user.name(), user.getUsername(), user.role(), user.barberId())));
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 72) String password
    ) {
        @AssertTrue(message = "Password exceeds the supported length.")
        public boolean isPasswordLengthValid() {
            return PasswordPolicy.isWithinBcryptLimit(password);
        }
    }

    public record UserResponse(UUID id, UUID tenantId, String tenantSlug, String tenantName, String name,
                               String email, UserRole role, UUID barberId) {
    }

    public enum AccountType { ANONYMOUS, STAFF, CUSTOMER }

    public record SessionResponse(AccountType accountType, UserResponse staff,
                                  CustomerAccountService.ProfileResponse customer) {
        static final SessionResponse ANONYMOUS = new SessionResponse(AccountType.ANONYMOUS, null, null);
    }

    public record CsrfResponse(String headerName, String token) {
    }
}
