package com.polling.engine.exception;

public class InvalidOptionException extends RuntimeException {
    public InvalidOptionException(String optionId, String pollCode) {
        super("Option '" + optionId + "' does not belong to poll '" + pollCode + "'");
    }
}
