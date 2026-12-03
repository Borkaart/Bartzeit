package br.com.bartzeit.shared.error;

/**
 * A request that conflicts with the current state (double booking, duplicate e-mail...).
 * The optional code lets clients show a specific message without parsing English text.
 */
public class ConflictException extends RuntimeException {
    private final String code;

    public ConflictException(String message) {
        this("CONFLICT", message);
    }

    public ConflictException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
