package com.metrodaily.layout.model;

/** Thrown when a request is structurally invalid before any search starts. */
public class InvalidRequestException extends RuntimeException {
    public InvalidRequestException(String message) {
        super(message);
    }
}
