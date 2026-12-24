package org.kata.payment.infrastructure.adapter.in.rest;

import org.kata.payment.domain.exception.PaymentNotFoundException;
import org.kata.payment.domain.usecase.investigation.InvestigationTimeout;
import org.kata.payment.domain.usecase.investigation.InvestigationUnavailable;
import org.kata.payment.domain.usecase.investigation.InvalidInvestigationRequest;
import org.kata.payment.domain.usecase.investigation.InvalidModelResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = InvestigationController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class InvestigationControllerAdvice {

    private static final Logger LOGGER = LoggerFactory.getLogger(InvestigationControllerAdvice.class);

    @ExceptionHandler({InvalidInvestigationRequest.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> handleInvalidRequest(Exception exception) {
        return response(HttpStatus.BAD_REQUEST, "Invalid investigation request.");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException exception) {
        return response(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported content type.");
    }

    @ExceptionHandler(PaymentNotFoundException.class)
    public ResponseEntity<ErrorResponse> handlePaymentNotFound(PaymentNotFoundException exception) {
        return response(HttpStatus.NOT_FOUND, "Payment not found.");
    }

    @ExceptionHandler(InvestigationUnavailable.class)
    public ResponseEntity<ErrorResponse> handleUnavailable(InvestigationUnavailable exception) {
        return response(HttpStatus.SERVICE_UNAVAILABLE, "AI investigations are unavailable.");
    }

    @ExceptionHandler(InvestigationTimeout.class)
    public ResponseEntity<ErrorResponse> handleTimeout(InvestigationTimeout exception) {
        return response(HttpStatus.GATEWAY_TIMEOUT, "AI investigation timed out.");
    }

    @ExceptionHandler(InvalidModelResponse.class)
    public ResponseEntity<ErrorResponse> handleInvalidModelResponse(InvalidModelResponse exception) {
        return response(HttpStatus.BAD_GATEWAY, "AI provider returned an invalid response.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception exception) {
        LOGGER.error("Unexpected investigation error type={}", exception.getClass().getName());
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected investigation error.");
    }

    private static ResponseEntity<ErrorResponse> response(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(status.value(), message));
    }

    public record ErrorResponse(int status, String message) {}
}