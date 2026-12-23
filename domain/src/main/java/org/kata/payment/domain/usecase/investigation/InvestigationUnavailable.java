package org.kata.payment.domain.usecase.investigation;

public class InvestigationUnavailable extends RuntimeException {

    public InvestigationUnavailable() {
        super("Investigation provider is unavailable");
    }
}