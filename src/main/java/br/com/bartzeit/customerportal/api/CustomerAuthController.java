package br.com.bartzeit.customerportal.api;

import br.com.bartzeit.customerportal.application.CustomerAccountService;
import br.com.bartzeit.customerportal.domain.CustomerPrincipal;
import br.com.bartzeit.identity.domain.PasswordPolicy;
import br.com.bartzeit.shared.security.SessionAuthenticator;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customer/auth")
public class CustomerAuthController {
    private final CustomerAccountService accountService;
    private final SessionAuthenticator sessionAuthenticator;

    public CustomerAuthController(CustomerAccountService accountService, SessionAuthenticator sessionAuthenticator) {
        this.accountService = accountService;
        this.sessionAuthenticator = sessionAuthenticator;
    }

    /** Creates a customer account and signs it in. */
    @PostMapping("/register")
    public ResponseEntity<CustomerAccountService.ProfileResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest servletRequest, HttpServletResponse servletResponse) {
        CustomerPrincipal account = accountService.register(new CustomerAccountService.RegisterRequest(
                request.name(), request.email(), request.phone(), request.password()));
        sessionAuthenticator.establish(UsernamePasswordAuthenticationToken.authenticated(
                account, null, account.getAuthorities()), servletRequest, servletResponse);
        return ResponseEntity.status(HttpStatus.CREATED).body(CustomerAccountService.toProfile(account));
    }

    @PostMapping("/login")
    public CustomerAccountService.ProfileResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest, HttpServletResponse servletResponse) {
        var authentication = accountService.authenticate(request.email(), request.password());
        sessionAuthenticator.establish(authentication, servletRequest, servletResponse);
        return CustomerAccountService.toProfile((CustomerPrincipal) authentication.getPrincipal());
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 40) String phone,
            @NotBlank @Size(min = 10, max = 72) String password
    ) {
        @AssertTrue(message = "Password exceeds the supported length.")
        public boolean isPasswordLengthValid() {
            return PasswordPolicy.isWithinBcryptLimit(password);
        }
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
}
