package com.cinema.util;

public class DataAccessException extends CinemaException {
    public DataAccessException(String message, Throwable cause) { super(message, cause); }
    public DataAccessException(String message) { super(message); }
}
