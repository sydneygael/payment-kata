package org.kata.payment.domain.usecase.investigation;

public class InvestigationTimeout extends RuntimeException {

    public InvestigationTimeout() {
        super("Investigation provider timed out");
    }
}