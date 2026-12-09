package com.gym.exception;

public class GymException extends Exception {

    private static final long serialVersionUID = 1L;

    public GymException() {
        super();
    }

    public GymException(String message) {
        super(message);
    }

    public GymException(String message, Throwable cause) {
        super(message, cause);
    }
}
