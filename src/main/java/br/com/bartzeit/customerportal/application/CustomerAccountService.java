package br.com.bartzeit.customerportal.application;

import br.com.bartzeit.customerportal.domain.CustomerPrincipal;
import br.com.bartzeit.customerportal.infrastructure.CustomerAccountRepository;
import br.com.bartzeit.customers.infrastructure.CustomerRepository;
import br.com.bartzeit.shared.error.ConflictException;
import br.com.bartzeit.shared.error.SessionRevokedException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class CustomerAccountService {
    private final CustomerAccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    /** Dedicated manager: customer credentials are never checked against staff accounts and vice versa. */
    private final AuthenticationManager customerAuthenticationManager;

    public CustomerAccountService(CustomerAccountRepository accountRepository, CustomerRepository customerRepository,
                                  PasswordEncoder passwordEncoder) {
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(username ->
                accountRepository.findByEmail(normalizeEmail(username))
                        .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials.")));
        provider.setPasswordEncoder(passwordEncoder);
        this.customerAuthenticationManager = new ProviderManager(provider);
    }

    @Transactional
    public CustomerPrincipal register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (accountRepository.existsByEmail(email)) {
            throw new ConflictException("EMAIL_IN_USE", "The email is already registered.");
        }
        CustomerPrincipal account = new CustomerPrincipal(UUID.randomUUID(), request.name().trim(), email,
                blankToNull(request.phone()), passwordEncoder.encode(request.password()), true);
        try {
            accountRepository.insert(account);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("EMAIL_IN_USE", "The email is already registered.");
        }
        return account;
    }

    public Authentication authenticate(String email, String password) {
        return customerAuthenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(normalizeEmail(email), password));
    }

    public ProfileResponse getProfile(CustomerPrincipal principal) {
        return toProfile(requireActive(principal));
    }

    /** Updates the account and the contact data the barbershops see for this customer. */
    @Transactional
    public ProfileResponse updateProfile(CustomerPrincipal principal, UpdateProfileRequest request) {
        CustomerPrincipal account = requireActive(principal);
        String name = request.name().trim();
        String phone = blankToNull(request.phone());
        accountRepository.updateProfile(account.id(), name, phone);
        customerRepository.updateContactForAccount(account.id(), name, phone);
        return toProfile(requireActive(principal));
    }

    public CustomerPrincipal requireActive(CustomerPrincipal principal) {
        if (principal == null) {
            throw new SessionRevokedException();
        }
        return accountRepository.findById(principal.id())
                .filter(CustomerPrincipal::isEnabled)
                .orElseThrow(SessionRevokedException::new);
    }

    public static ProfileResponse toProfile(CustomerPrincipal account) {
        return new ProfileResponse(account.id(), account.name(), account.getUsername(), account.phone());
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record RegisterRequest(String name, String email, String phone, String password) {
    }

    public record UpdateProfileRequest(String name, String phone) {
    }

    public record ProfileResponse(UUID id, String name, String email, String phone) {
    }
}
