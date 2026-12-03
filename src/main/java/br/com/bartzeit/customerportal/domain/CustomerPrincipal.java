package br.com.bartzeit.customerportal.domain;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * A marketplace customer account. It is not tenant scoped: one account books at any barbershop.
 * Kept separate from staff accounts so a customer session can never reach tenant management routes.
 */
public class CustomerPrincipal implements UserDetails {
    public static final String ROLE = "CUSTOMER";

    private final UUID id;
    private final String name;
    private final String email;
    private final String phone;
    private final String passwordHash;
    private final boolean active;

    public CustomerPrincipal(UUID id, String name, String email, String phone, String passwordHash, boolean active) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.passwordHash = passwordHash;
        this.active = active;
    }

    public UUID id() { return id; }
    public String name() { return name; }
    public String phone() { return phone; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + ROLE));
    }

    @Override
    public String getPassword() { return passwordHash; }

    @Override
    public String getUsername() { return email; }

    @Override
    public boolean isAccountNonLocked() { return active; }

    @Override
    public boolean isEnabled() { return active; }
}
