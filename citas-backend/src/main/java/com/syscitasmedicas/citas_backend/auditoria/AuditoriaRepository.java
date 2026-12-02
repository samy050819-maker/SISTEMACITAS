package com.syscitasmedicas.citas_backend.auditoria;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Repository
public class AuditoriaRepository {

    private final JdbcTemplate jdbcTemplate;

    public AuditoriaRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private final RowMapper<AuditoriaDTO> rowMapper = (rs, rowNum) -> new AuditoriaDTO(
            rs.getLong("ID_LOG"),
            rs.getString("USUARIO_ORACLE"),
            rs.getString("ACCION"),
            rs.getString("TABLA_AFECTADA"),
            rs.getString("DETALLES"),
            rs.getString("FECHA_HORA")
    );

    public List<AuditoriaDTO> findAll(String accion, String tablaAfectada, LocalDate fechaInicio, LocalDate fechaFin) {
        StringBuilder sql = new StringBuilder("""
                SELECT ID_LOG,
                       USUARIO_ORACLE,
                       ACCION,
                       TABLA_AFECTADA,
                       DETALLES,
                       TO_CHAR(FECHA_HORA, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA
                FROM LOG_AUDITORIA
                WHERE 1 = 1
                """);

        List<Object> params = new ArrayList<>();
        if (accion != null && !accion.isBlank()) {
            sql.append(" AND UPPER(ACCION) = UPPER(?)");
            params.add(accion.trim());
        }
        if (tablaAfectada != null && !tablaAfectada.isBlank()) {
            sql.append(" AND UPPER(TABLA_AFECTADA) = UPPER(?)");
            params.add(tablaAfectada.trim());
        }
        if (fechaInicio != null) {
            sql.append(" AND FECHA_HORA >= CAST(? AS TIMESTAMP)");
            params.add(java.sql.Date.valueOf(fechaInicio));
        }
        if (fechaFin != null) {
            sql.append(" AND FECHA_HORA < CAST(? AS TIMESTAMP)");
            params.add(java.sql.Date.valueOf(fechaFin.plusDays(1)));
        }

        sql.append(" ORDER BY ID_LOG DESC FETCH FIRST 200 ROWS ONLY");
        return jdbcTemplate.query(sql.toString(), rowMapper, params.toArray());
    }

    public List<AuditoriaDTO> findAlertasStock() {
        String sql = """
                SELECT ID_LOG,
                       USUARIO_ORACLE,
                       ACCION,
                       TABLA_AFECTADA,
                       DETALLES,
                       TO_CHAR(FECHA_HORA, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA
                FROM LOG_AUDITORIA
                WHERE ACCION = 'ALERTA STOCK'
                ORDER BY ID_LOG DESC
                FETCH FIRST 100 ROWS ONLY
                """;
        return jdbcTemplate.query(sql, rowMapper);
    }
}
