package com.polling.engine.exception;

public class VoteNotFoundException extends RuntimeException {
    public VoteNotFoundException(String pollCode, String userId) {
        super("No vote found for user '" + userId + "' on poll '" + pollCode + "'");
    }
}
