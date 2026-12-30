// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.starter;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Every error leaves as an RFC 9457 problem document, never as a stack trace. */
@RestControllerAdvice
public class ErrorResponses extends ResponseEntityExceptionHandler {

    /** Trying again will not help. Callers use this to stop retrying. */
    public static class Refused extends RuntimeException {
        private final HttpStatus status;

        public Refused(HttpStatus status, String reason) {
            super(reason);
            this.status = status;
        }
    }

    @ExceptionHandler
    ProblemDetail refused(Refused e) {
        return ProblemDetail.forStatusAndDetail(e.status, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail badInput(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }
}
