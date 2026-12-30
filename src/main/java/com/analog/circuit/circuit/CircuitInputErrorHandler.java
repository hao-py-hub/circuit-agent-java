package com.analog.circuit.circuit;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class CircuitInputErrorHandler {
    @ExceptionHandler(CircuitInputException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ErrorResponse invalid(CircuitInputException exception) {
        return new ErrorResponse(exception.getMessage());
    }

    public record ErrorResponse(String error) {}
}
