package com.graphql.example.exception;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestControllerAdvice
@Slf4j
public class GraphQLExceptionHandler {

    @ExceptionHandler(ConstraintViolationException.class)
    public List<GraphQLError> handleConstraintViolation(ConstraintViolationException ex,
                                                        HttpServletRequest request) {

        log.warn("Validation error on {}: {}", request.getRequestURI(), ex.getMessage());

        return ex.getConstraintViolations()
                .stream()
                .map(this::toError)
                .collect(Collectors.toList());
    }

    private GraphQLError toError(ConstraintViolation<?> violation) {
        // Example: "name: must not be blank"
        String message = violation.getPropertyPath() + ": " + violation.getMessage();

        return GraphqlErrorBuilder.newError()
                .errorType(ErrorType.BAD_REQUEST)
                .message(message)
                .build();
    }

    // You can also intercept other exceptions (e.g. ProductNotFoundException)
    // and map them to a NOT_FOUND GraphQL error if you like.
}
