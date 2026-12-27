package com.major.lead_scout.service;

public class InsufficientEvidenceException extends RuntimeException {
    public InsufficientEvidenceException(String message) {
        super(message);
    }
}
