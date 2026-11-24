package com.raccoonbank.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.raccoonbank.exception.ConflictException;
import com.raccoonbank.exception.ImportException;
import com.raccoonbank.exception.NotFoundException;
import com.raccoonbank.exception.ValidationException;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler(DataSize.ofMegabytes(7));

    @Test
    void mapsDomainExceptionsToTheExpectedStatus() {
        assertEquals(HttpStatus.CONFLICT, status(handler.handleLedger(new ConflictException("taken"))));
        assertEquals(HttpStatus.NOT_FOUND, status(handler.handleLedger(new NotFoundException("gone"))));
        assertEquals(HttpStatus.BAD_REQUEST,
                status(handler.handleLedger(new ValidationException("bad"))));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR,
                status(handler.handleLedger(new ImportException("unreadable"))));
    }

    @Test
    void usesTheConfiguredSizeInTheUploadErrorMessage() {
        ProblemDetail problem = handler.handleFileTooLarge(new MaxUploadSizeExceededException(7L));

        assertEquals(HttpStatus.CONTENT_TOO_LARGE, status(problem));
        assertTrue(problem.getDetail().contains("7 MB"), problem.getDetail());
    }

    @Test
    void keepsTheImportTitleOnlyForImportErrors() {
        assertEquals("Import failed", handler.handleLedger(new ImportException("bad file")).getTitle());
        assertEquals("Conflict", handler.handleLedger(new ConflictException("taken")).getTitle());
    }

    private static HttpStatus status(ProblemDetail problem) {
        return HttpStatus.valueOf(problem.getStatus());
    }
}
