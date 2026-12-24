package org.kata.payment.domain.usecase.investigation;

public class InvalidInvestigationRequest extends RuntimeException {

    public InvalidInvestigationRequest() {
        super("Invalid investigation request");
    }
}