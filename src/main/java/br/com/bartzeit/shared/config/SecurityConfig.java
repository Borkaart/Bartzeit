package br.com.bartzeit.shared.config;

import br.com.bartzeit.customerportal.domain.CustomerPrincipal;
import br.com.bartzeit.identity.domain.UserRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    private static final String OWNER = UserRole.OWNER.name();
    private static final String STAFF = UserRole.STAFF.name();
    private static final String BARBER = UserRole.BARBER.name();

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                  CorsConfigurationSource corsConfigurationSource,
                                                  CsrfTokenRepository csrfTokenRepository,
                                                  SecurityContextRepository securityContextRepository,
                                                  LogoutSuccessHandler logoutSuccessHandler) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource))
            .csrf(csrf -> csrf.csrfTokenRepository(csrfTokenRepository))
            .securityContext(context -> context.securityContextRepository(securityContextRepository))
            .sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()))
            .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .authorizeHttpRequests(auth -> auth
                // Public bootstrap, marketplace catalog and sign-in/up endpoints.
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/api/auth/csrf", "/api/auth/session").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/public/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/onboarding", "/api/auth/login",
                        "/api/customer/auth/register", "/api/customer/auth/login").permitAll()

                // Customer self-service area.
                .requestMatchers("/api/customer/**").hasRole(CustomerPrincipal.ROLE)

                // Barber area: any tenant account; the service requires a linked barber profile.
                .requestMatchers("/api/v1/barbershops/*/me/**").hasAnyRole(OWNER, STAFF, BARBER)

                // Owner-only management.
                .requestMatchers("/api/v1/barbershops/*/users", "/api/v1/barbershops/*/users/**").hasRole(OWNER)
                .requestMatchers(HttpMethod.GET, "/api/v1/barbershops/*/dashboard").hasRole(OWNER)
                .requestMatchers(HttpMethod.PUT, "/api/v1/barbershops/*").hasRole(OWNER)
                .requestMatchers(HttpMethod.POST,
                        "/api/v1/barbershops/*/services",
                        "/api/v1/barbershops/*/barbers").hasRole(OWNER)
                .requestMatchers(HttpMethod.PUT,
                        "/api/v1/barbershops/*/services/*",
                        "/api/v1/barbershops/*/barbers/*").hasRole(OWNER)
                .requestMatchers(HttpMethod.PATCH, "/api/v1/barbershops/*/services/*/status").hasRole(OWNER)

                // Front desk (owner + staff).
                .requestMatchers(HttpMethod.POST,
                        "/api/v1/barbershops/*/customers",
                        "/api/v1/barbershops/*/appointments",
                        "/api/v1/barbershops/*/barbers/*/blocks").hasAnyRole(OWNER, STAFF)
                .requestMatchers(HttpMethod.PATCH,
                        "/api/v1/barbershops/*/barbers/*/status",
                        "/api/v1/barbershops/*/appointments/*/status").hasAnyRole(OWNER, STAFF)
                .requestMatchers(HttpMethod.PUT,
                        "/api/v1/barbershops/*/appointments/*",
                        "/api/v1/barbershops/*/customers/*").hasAnyRole(OWNER, STAFF)
                .requestMatchers(HttpMethod.DELETE, "/api/v1/barbershops/*/barbers/*/blocks/*").hasAnyRole(OWNER, STAFF)
                .requestMatchers(HttpMethod.GET, "/api/v1/barbershops").hasAnyRole(OWNER, STAFF, BARBER)
                .requestMatchers(HttpMethod.GET, "/api/v1/barbershops/**").hasAnyRole(OWNER, STAFF)

                .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
                .anyRequest().denyAll()
            )
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable())
            .logout(logout -> logout
                    .logoutUrl("/api/auth/logout")
                    .logoutSuccessHandler(logoutSuccessHandler));

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public SessionAuthenticationStrategy sessionAuthenticationStrategy() {
        return new ChangeSessionIdAuthenticationStrategy();
    }

    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        HttpSessionCsrfTokenRepository repository = new HttpSessionCsrfTokenRepository();
        repository.setHeaderName("X-CSRF-TOKEN");
        return repository;
    }

    @Bean
    public LogoutSuccessHandler logoutSuccessHandler() {
        return (request, response, authentication) -> response.setStatus(HttpStatus.NO_CONTENT.value());
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        // Browsers send Origin on every POST, even same-origin ones proxied by Vercel to this API:
        // the frontend's public origin must be listed here, or Spring rejects the request with 403.
        config.setAllowedOriginPatterns(allowedOrigins.stream().map(String::trim).filter(o -> !o.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Content-Type", "Accept", "X-CSRF-TOKEN"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
