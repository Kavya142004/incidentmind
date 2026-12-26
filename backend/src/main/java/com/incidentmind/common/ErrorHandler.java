package com.incidentmind.common;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Every error has the same shape: {"error": {"code": ..., "message": ..., "fields": {...}}} */
@RestControllerAdvice
public class ErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandler.class);

    public static Map<String, Object> body(HttpStatus status, String message, Map<String, String> fields) {
        var error = new LinkedHashMap<String, Object>();
        error.put("code", status.name().toLowerCase());
        error.put("message", message);
        if (!fields.isEmpty()) {
            error.put("fields", fields);
        }
        return Map.of("error", error);
    }

    private static ResponseEntity<Object> answer(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(body(status, message, Map.of()));
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Object> known(ApiException error) {
        return answer(error.getStatus(), error.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Object> wrongForm(MethodArgumentNotValidException error) {
        var fields = new LinkedHashMap<String, String>();
        for (var field : error.getBindingResult().getFieldErrors()) {
            String name = field.getField().replaceAll("([A-Z])", "_$1").toLowerCase(); // fullName -> full_name
            fields.putIfAbsent(name, field.getDefaultMessage());
        }
        var status = HttpStatus.UNPROCESSABLE_CONTENT;
        return ResponseEntity.status(status).body(body(status, "Please check the form.", fields));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Object> unreadable(Exception error) {
        return answer(HttpStatus.UNPROCESSABLE_CONTENT, "The request has a wrong value.");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<Object> changedByOthers(OptimisticLockingFailureException error) {
        return answer(HttpStatus.CONFLICT, "Somebody else changed this incident. Load it again.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> denied(AccessDeniedException error) {
        return answer(HttpStatus.FORBIDDEN, "You do not have permission to do this.");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Object> noSuchPage(NoResourceFoundException error) {
        return answer(HttpStatus.NOT_FOUND, "Not found.");
    }

    /** Somebody closed the browser while it was listening for live messages. That is normal. */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void browserIsGone(AsyncRequestNotUsableException error) {}

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unknown(Exception error) {
        if (error instanceof ErrorResponse response) { // for example a wrong method
            var status = HttpStatus.valueOf(response.getStatusCode().value());
            return answer(status, status.getReasonPhrase());
        }
        log.error("Unexpected error", error); // the details are for us, not for the user
        return answer(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong. Please try again.");
    }
}
