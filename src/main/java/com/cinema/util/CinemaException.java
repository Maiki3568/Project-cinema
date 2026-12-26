package com.cinema.util;

/** Base runtime exception for domain/service errors with user-friendly Vietnamese messages. */
public class CinemaException extends RuntimeException {
    public CinemaException(String message) {
        super(message);
    }
    public CinemaException(String message, Throwable cause) {
        super(message, cause);
    }
}
