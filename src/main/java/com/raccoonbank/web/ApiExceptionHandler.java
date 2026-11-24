package com.raccoonbank.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.util.unit.DataSize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.raccoonbank.csv.CsvException;
import com.raccoonbank.exception.ConflictException;
import com.raccoonbank.exception.ImportException;
import com.raccoonbank.exception.LedgerException;
import com.raccoonbank.exception.NotFoundException;
import com.raccoonbank.exception.ValidationException;

@RestControllerAdvice
public class ApiExceptionHandler {

    private final DataSize maxFileSize;

    public ApiExceptionHandler(
            @Value("${spring.servlet.multipart.max-file-size}") DataSize maxFileSize) {
        this.maxFileSize = maxFileSize;
    }

    /**
     * The one place where domain errors become HTTP responses. Services throw
     * subclasses of {@link LedgerException} and never mention a status code.
     */
    @ExceptionHandler(LedgerException.class)
    public ProblemDetail handleLedger(LedgerException ex) {
        if (ex instanceof ConflictException) {
            return problem(HttpStatus.CONFLICT, "Conflict", ex.getMessage());
        }
        if (ex instanceof NotFoundException) {
            return problem(HttpStatus.NOT_FOUND, "Not found", ex.getMessage());
        }
        if (ex instanceof ValidationException) {
            return problem(HttpStatus.BAD_REQUEST, "Invalid request", ex.getMessage());
        }
        if (ex instanceof ImportException) {
            return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Import failed", ex.getMessage());
        }
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error", ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleBadRequest(IllegalArgumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", ex.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleFileTooLarge(MaxUploadSizeExceededException ex) {
        return problem(HttpStatus.CONTENT_TOO_LARGE, "File too large",
                "The OFX file exceeds the " + maxFileSize.toMegabytes() + " MB limit.");
    }

    @ExceptionHandler(CsvException.class)
    public ProblemDetail handleCsvError(CsvException ex) {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Data file error",
                ex.getMessage() + " Check the CSV files in the data directory.");
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail detailBody = ProblemDetail.forStatusAndDetail(status, detail);
        detailBody.setTitle(title);
        return detailBody;
    }
}
