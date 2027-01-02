package com.faultlensAI.faultlens.exception;

public final class InvalidIncidentIdException extends RuntimeException {
    public InvalidIncidentIdException() {
        super("Incident ID must be a positive integer");
    }
}
