package com.safeway.tech.infra.exception.handler;

import com.safeway.tech.infra.exception.CoordinatesNotValidException;
import com.safeway.tech.infra.exception.OperationNotAllowedException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void returnsForbiddenForOperationNotAllowedAndAccessDenied() {
        ResponseEntity<String> opResp = handler.handleForbidden(
                new OperationNotAllowedException("User is not allowed"));
        ResponseEntity<String> secResp = handler.handleForbidden(
                new AccessDeniedException("Access is denied"));

        assertEquals(HttpStatus.FORBIDDEN, opResp.getStatusCode());
        assertEquals("User is not allowed", opResp.getBody());
        assertEquals(HttpStatus.FORBIDDEN, secResp.getStatusCode());
    }

    @Test
    void returnsBadRequestForCoordinatesAndIllegalArgument() {
        ResponseEntity<String> coordResp = handler.handleBadRequest(
                new CoordinatesNotValidException("Invalid coordinates"));
        ResponseEntity<String> argResp = handler.handleBadRequest(
                new IllegalArgumentException("Attendance is not in progress"));

        assertEquals(HttpStatus.BAD_REQUEST, coordResp.getStatusCode());
        assertEquals("Invalid coordinates", coordResp.getBody());
        assertEquals(HttpStatus.BAD_REQUEST, argResp.getStatusCode());
        assertEquals("Attendance is not in progress", argResp.getBody());
    }

    @Test
    void returnsInternalServerErrorWithSafeMessageForUnexpectedException() {
        ResponseEntity<String> resp = handler.handleException(
                new IllegalStateException("Sensitive internal error"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, resp.getStatusCode());
        assertEquals("Internal server error", resp.getBody());
    }
}
