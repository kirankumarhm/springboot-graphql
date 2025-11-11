package com.graphql.example.exception;

import com.fasterxml.jackson.annotation.*;
import lombok.*;
import java.time.*;

@Getter @Setter @AllArgsConstructor @NoArgsConstructor @Builder
public class ApiError {
    private Instant timestamp = Instant.now();
    private int status;
    private String error;
    private String path;
    private String message;
}