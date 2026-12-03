package com.syscitasmedicas.citas_backend.config;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLException;
import java.time.format.DateTimeParseException;
import java.util.Set;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Set<Integer> CONFLICT_CODES = Set.of(20001, 20022, 20023, 20024, 20039, 20041);
    private static final Set<Integer> FORBIDDEN_CODES = Set.of(20037);
    private static final Set<Integer> NOT_FOUND_CODES = Set.of(20003, 20007, 20009, 20030, 20032, 20034, 20036, 20038);
    private static final Set<Integer> BAD_REQUEST_CODES = Set.of(
            20002, 20004, 20005, 20006, 20008, 20010, 20011, 20012,
            20019, 20020, 20021, 20025, 20026, 20027, 20028, 20029,
            20031, 20033, 20035, 20040, 20042, 20043, 20044
    );

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<OracleErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new OracleErrorResponse(0, "No tiene permisos para realizar esta operación."));
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class, DateTimeParseException.class})
    public ResponseEntity<OracleErrorResponse> handleBadInput(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new OracleErrorResponse(0, ex.getMessage()));
    }

    @ExceptionHandler({UncategorizedSQLException.class, DataAccessException.class})
    public ResponseEntity<OracleErrorResponse> handleOracleException(DataAccessException ex) {
        SQLException sqlEx = extractSQLException(ex);
        if (sqlEx != null) {
            int errorCode = sqlEx.getErrorCode();
            String cleanMessage = limpiarMensajeOracle(sqlEx.getMessage());

            HttpStatus status;
            if (CONFLICT_CODES.contains(errorCode)) {
                status = HttpStatus.CONFLICT;
            } else if (FORBIDDEN_CODES.contains(errorCode)) {
                status = HttpStatus.FORBIDDEN;
            } else if (NOT_FOUND_CODES.contains(errorCode)) {
                status = HttpStatus.NOT_FOUND;
            } else if (BAD_REQUEST_CODES.contains(errorCode)) {
                status = HttpStatus.BAD_REQUEST;
            } else {
                status = HttpStatus.INTERNAL_SERVER_ERROR;
            }

            return ResponseEntity.status(status)
                    .body(new OracleErrorResponse(errorCode, cleanMessage));
        }

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new OracleErrorResponse(0, ex.getMessage()));
    }

    private SQLException extractSQLException(DataAccessException ex) {
        Throwable cause = ex.getCause();
        while (cause != null) {
            if (cause instanceof SQLException sqlException) {
                return sqlException;
            }
            cause = cause.getCause();
        }
        return null;
    }

    private String limpiarMensajeOracle(String mensaje) {
        if (mensaje == null) return "Error desconocido";
        // Remove ORA-XXXXX: prefix
        String limpio = mensaje.replaceAll("ORA-\\d{5}:\\s*", "");
        // Remove ORA-06512 stack trace lines
        int idx = limpio.indexOf("\nORA-06512");
        if (idx > 0) {
            limpio = limpio.substring(0, idx);
        }
        return limpio.trim();
    }
}
