package com.polling.engine.exception;

public class PollClosedException extends RuntimeException {
    public PollClosedException(String code) {
        super("Poll is closed or expired: " + code);
    }
}
