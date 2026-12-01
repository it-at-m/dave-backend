package de.muenchen.dave.exceptions;

public class InvalidExternalZaehlungException extends IllegalArgumentException {

    public InvalidExternalZaehlungException(final String message) {
        super(message);
    }

    public InvalidExternalZaehlungException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
