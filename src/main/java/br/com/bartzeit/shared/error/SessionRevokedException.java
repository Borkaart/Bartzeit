package br.com.bartzeit.shared.error;

/** The session belongs to an account or tenant that has since been deactivated. */
public class SessionRevokedException extends RuntimeException {
    public SessionRevokedException() {
        super("The account for this session is no longer active.");
    }
}
