package org.ikigaidigital.timedeposit.application;

/** A request that violates a use-case rule; adapters map it to a client error. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
