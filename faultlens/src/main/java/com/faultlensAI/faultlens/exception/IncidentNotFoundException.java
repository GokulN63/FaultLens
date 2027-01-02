package com.faultlensAI.faultlens.exception;

public final class IncidentNotFoundException extends RuntimeException {
    public IncidentNotFoundException() {
        super("Incident not found");
    }
}
