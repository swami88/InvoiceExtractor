package com.invextract.invoice_extractor.controller;

import com.invextract.invoice_extractor.dto.ErrorResponseDto;
import com.invextract.invoice_extractor.exception.InvalidStateTransitionException;
import com.invextract.invoice_extractor.exception.InvalidUploadException;
import com.invextract.invoice_extractor.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;
import java.util.Collections;
import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(InvalidUploadException.class)
    public ResponseEntity<ErrorResponseDto> handleInvalidUpload(InvalidUploadException ex) {
        String correlationId = getCorrelationId();
        log.warn("[{}] Invalid upload: {}", correlationId, ex.getMessage());
        ErrorResponseDto error = new ErrorResponseDto(
                correlationId,
                "INVALID_UPLOAD",
                ex.getMessage(),
                Instant.now(),
                Collections.emptyMap()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponseDto> handleResourceNotFound(ResourceNotFoundException ex) {
        String correlationId = getCorrelationId();
        log.warn("[{}] Resource not found: {}", correlationId, ex.getMessage());
        ErrorResponseDto error = new ErrorResponseDto(
                correlationId,
                "RESOURCE_NOT_FOUND",
                ex.getMessage(),
                Instant.now(),
                Collections.emptyMap()
        );
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
    }

    @ExceptionHandler(InvalidStateTransitionException.class)
    public ResponseEntity<ErrorResponseDto> handleInvalidStateTransition(InvalidStateTransitionException ex) {
        String correlationId = getCorrelationId();
        log.warn("[{}] Invalid state transition: {}", correlationId, ex.getMessage());
        ErrorResponseDto error = new ErrorResponseDto(
                correlationId,
                "INVALID_STATE_TRANSITION",
                ex.getMessage(),
                Instant.now(),
                Collections.emptyMap()
        );
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponseDto> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex) {
        String correlationId = getCorrelationId();
        log.warn("[{}] Max upload size exceeded: {}", correlationId, ex.getMessage());
        ErrorResponseDto error = new ErrorResponseDto(
                correlationId,
                "FILE_TOO_LARGE",
                "Uploaded file exceeds maximum allowed size",
                Instant.now(),
                Collections.emptyMap()
        );
        return ResponseEntity.status(HttpStatus.valueOf(413)).body(error);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponseDto> handleGenericException(Exception ex) {
        String correlationId = getCorrelationId();
        log.error("[{}] Internal server error: {}", correlationId, ex.getMessage(), ex);
        ErrorResponseDto error = new ErrorResponseDto(
                correlationId,
                "INTERNAL_SERVER_ERROR",
                "An unexpected error occurred while processing the request",
                Instant.now(),
                Collections.emptyMap()
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }

    private String getCorrelationId() {
        String id = MDC.get("correlationId");
        return id != null ? id : UUID.randomUUID().toString();
    }
}
