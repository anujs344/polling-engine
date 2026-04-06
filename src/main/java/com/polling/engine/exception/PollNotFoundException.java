package com.polling.engine.exception;

public class PollNotFoundException extends RuntimeException {
    public PollNotFoundException(String code) {
        super("Poll not found with code: " + code);
    }
}
