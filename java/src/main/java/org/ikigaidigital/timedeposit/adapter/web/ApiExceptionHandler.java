package org.ikigaidigital.timedeposit.adapter.web;

import jakarta.validation.ConstraintViolationException;
import org.ikigaidigital.timedeposit.application.InvalidRequestException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps contract and use-case violations to 400; anything else stays a server error. */
@RestControllerAdvice
class ApiExceptionHandler {

    @ExceptionHandler(InvalidRequestException.class)
    ProblemDetail invalidRequest(InvalidRequestException exception) {
        return badRequest(exception.getMessage());
    }

    /** Raised by the bounds generated from the OpenAPI contract (the API interface is {@code @Validated}). */
    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail constraintViolation(ConstraintViolationException exception) {
        return badRequest(exception.getMessage());
    }

    private static ProblemDetail badRequest(String detail) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }
}
