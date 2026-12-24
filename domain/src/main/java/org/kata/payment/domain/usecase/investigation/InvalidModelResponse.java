package org.kata.payment.domain.usecase.investigation;

public class InvalidModelResponse extends RuntimeException {

    public InvalidModelResponse() {
        super("Invalid investigation model response");
    }
}