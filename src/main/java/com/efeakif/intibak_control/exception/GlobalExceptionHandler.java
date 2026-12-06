package com.efeakif.intibak_control.exception;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

        @ExceptionHandler(IOException.class)
        public ResponseEntity<ErrorResponse> handleIOException(IOException exception,
                        HttpServletRequest httpServletRequest) {
                ErrorResponse errorResponse = ErrorResponse.builder().timestamp(LocalDateTime.now())
                                .status(HttpStatus.BAD_REQUEST.value()).message(exception.getMessage())
                                .path(httpServletRequest.getRequestURI()).build();

                return ResponseEntity.badRequest().body(errorResponse);

        }

        @ExceptionHandler(IllegalArgumentException.class)
        public ResponseEntity<ErrorResponse> handleIOException(IllegalArgumentException exception,
                        HttpServletRequest httpServletRequest) {
                ErrorResponse errorResponse = ErrorResponse.builder().timestamp(LocalDateTime.now())
                                .status(HttpStatus.BAD_REQUEST.value()).message(exception.getMessage())
                                .path(httpServletRequest.getRequestURI()).build();

                return ResponseEntity.badRequest().body(errorResponse);

        }

        @ExceptionHandler(ResourceNotFoundException.class)
        public ResponseEntity<ErrorResponse> handleIOException(ResourceNotFoundException exception,
                        HttpServletRequest httpServletRequest) {
                ErrorResponse errorResponse = ErrorResponse.builder().timestamp(LocalDateTime.now())
                                .status(HttpStatus.NOT_FOUND.value()).message(exception.getMessage())
                                .path(httpServletRequest.getRequestURI()).build();

                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(errorResponse);

        }

        @ExceptionHandler(DuplicateStatusException.class)
        public ResponseEntity<ErrorResponse> handleIOException(DuplicateStatusException exception,
                        HttpServletRequest httpServletRequest) {
                ErrorResponse errorResponse = ErrorResponse.builder().timestamp(LocalDateTime.now())
                                .status(HttpStatus.BAD_REQUEST.value()).message(exception.getMessage())
                                .path(httpServletRequest.getRequestURI()).build();

                return ResponseEntity.badRequest().body(errorResponse);

        }

        @ExceptionHandler(StaleAcademicYearException.class)
        public ResponseEntity<ErrorResponse> handleIOException(StaleAcademicYearException exception,
                        HttpServletRequest httpServletRequest) {
                ErrorResponse errorResponse = ErrorResponse.builder().timestamp(LocalDateTime.now())
                                .status(HttpStatus.BAD_REQUEST.value()).message(exception.getMessage())
                                .path(httpServletRequest.getRequestURI()).build();

                return ResponseEntity.badRequest().body(errorResponse);

        }

        @ExceptionHandler(UnfilledStatusException.class)
        public ResponseEntity<ErrorResponse> handleIOException(UnfilledStatusException exception,
                        HttpServletRequest httpServletRequest) {
                ErrorResponse errorResponse = ErrorResponse.builder().timestamp(LocalDateTime.now())
                                .status(HttpStatus.BAD_REQUEST.value()).message(exception.getMessage())
                                .path(httpServletRequest.getRequestURI()).build();

                return ResponseEntity.badRequest().body(errorResponse);

        }

        @ExceptionHandler(ConflictedState.class)
        public ResponseEntity<ErrorResponse> handleIOException(ConflictedState exception,
                        HttpServletRequest httpServletRequest) {
                ErrorResponse errorResponse = ErrorResponse.builder().timestamp(LocalDateTime.now())
                                .status(HttpStatus.BAD_REQUEST.value()).message(exception.getMessage())
                                .path(httpServletRequest.getRequestURI()).build();

                return ResponseEntity.badRequest().body(errorResponse);

        }

        @ExceptionHandler(BadCredentialsException.class)
        public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException exception,
                        HttpServletRequest httpServletRequest) {
                ErrorResponse errorResponse = ErrorResponse.builder()
                                .timestamp(LocalDateTime.now())
                                .status(HttpStatus.UNAUTHORIZED.value())
                                .error(HttpStatus.UNAUTHORIZED.getReasonPhrase())
                                .message("Invalid username or password")
                                .path(httpServletRequest.getRequestURI())
                                .build();

                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(errorResponse);
        }

        @ExceptionHandler(DisabledException.class)
        public ResponseEntity<ErrorResponse> handleDisabled(DisabledException exception,
                        HttpServletRequest httpServletRequest) {
                ErrorResponse errorResponse = ErrorResponse.builder()
                                .timestamp(LocalDateTime.now())
                                .status(HttpStatus.FORBIDDEN.value())
                                .error(HttpStatus.FORBIDDEN.getReasonPhrase())
                                .message("Account is disabled")
                                .path(httpServletRequest.getRequestURI())
                                .build();

                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(errorResponse);
        }

        @ExceptionHandler(MethodArgumentNotValidException.class)
        public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException exception,
                        HttpServletRequest httpServletRequest) {
                String message = exception.getBindingResult().getFieldErrors().stream()
                                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                                .collect(Collectors.joining(", "));

                ErrorResponse errorResponse = ErrorResponse.builder()
                                .timestamp(LocalDateTime.now())
                                .status(HttpStatus.BAD_REQUEST.value())
                                .error(HttpStatus.BAD_REQUEST.getReasonPhrase())
                                .message(message)
                                .path(httpServletRequest.getRequestURI())
                                .build();

                return ResponseEntity.badRequest().body(errorResponse);
        }

}
