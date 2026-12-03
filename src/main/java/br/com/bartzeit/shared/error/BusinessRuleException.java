package br.com.bartzeit.shared.error;

/**
 * A request that is well-formed but breaks a business rule (outside business hours,
 * cancellation window closed...). Mapped to HTTP 422 with a stable error code.
 */
public class BusinessRuleException extends RuntimeException {
    private final String code;

    public BusinessRuleException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
