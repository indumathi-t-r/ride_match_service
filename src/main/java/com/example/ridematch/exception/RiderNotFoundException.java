package com.example.ridematch.exception;

public class RiderNotFoundException extends RuntimeException {

    public RiderNotFoundException(Long riderId) {
        super("Rider not found: " + riderId);
    }
}
