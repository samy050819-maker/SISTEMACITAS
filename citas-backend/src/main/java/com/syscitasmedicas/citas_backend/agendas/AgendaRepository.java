package com.syscitasmedicas.citas_backend.agendas;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlOutParameter;
import org.springframework.jdbc.core.SqlParameter;
import org.springframework.jdbc.core.simple.SimpleJdbcCall;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class AgendaRepository {

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    public AgendaRepository(JdbcTemplate jdbcTemplate, DataSource dataSource) {
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
    }

    private final RowMapper<AgendaDTO> rowMapper = (rs, rowNum) -> new AgendaDTO(
            rs.getLong("ID_AGENDA"),
            rs.getLong("ID_MEDICO"),
            rs.getString("NOMBRE_MEDICO"),
            rs.getString("ESPECIALIDAD"),
            rs.getLong("ID_ESTADO"),
            rs.getString("ESTADO"),
            rs.getString("FECHA_HORA_INICIO"),
            rs.getString("FECHA_HORA_FIN")
    );

    public List<AgendaDTO> findAgendas(Long idMedico, LocalDate fecha) {
        StringBuilder sql = new StringBuilder("""
                SELECT a.ID_AGENDA,
                       a.ID_MEDICO,
                       m.NOMBRES || ' ' || m.APELLIDOS AS NOMBRE_MEDICO,
                       e.NOMBRE AS ESPECIALIDAD,
                       a.ID_ESTADO,
                       p_est.VALOR AS ESTADO,
                       TO_CHAR(a.FECHA_HORA_INICIO, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA_INICIO,
                       TO_CHAR(a.FECHA_HORA_FIN, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA_FIN
                FROM TBL_AGENDAS_MEDICOS a
                JOIN TBL_MEDICOS m ON a.ID_MEDICO = m.ID_MEDICO
                JOIN TBL_ESPECIALIDADES e ON m.ID_ESPECIALIDAD = e.ID_ESPECIALIDAD
                JOIN TBL_PARAMETROS p_est ON a.ID_ESTADO = p_est.ID_PARAMETRO
                WHERE 1 = 1
                """);

        List<Object> params = new ArrayList<>();
        if (idMedico != null) {
            sql.append(" AND a.ID_MEDICO = ?");
            params.add(idMedico);
        }
        if (fecha != null) {
            sql.append(" AND TRUNC(a.FECHA_HORA_INICIO) = ?");
            params.add(java.sql.Date.valueOf(fecha));
        }
        sql.append(" ORDER BY a.FECHA_HORA_INICIO DESC FETCH FIRST 200 ROWS ONLY");

        return jdbcTemplate.query(sql.toString(), rowMapper, params.toArray());
    }

    public Long crearBloqueAgenda(Long idMedico, LocalDateTime inicio, LocalDateTime fin) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_CITAS")
                .withProcedureName("PRC_CREAR_BLOQUE_AGENDA")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_MEDICO", Types.NUMERIC),
                        new SqlParameter("P_FECHA_HORA_INICIO", Types.TIMESTAMP),
                        new SqlParameter("P_FECHA_HORA_FIN", Types.TIMESTAMP),
                        new SqlOutParameter("P_ID_AGENDA", Types.NUMERIC)
                );

        Map<String, Object> params = new HashMap<>();
        params.put("P_ID_MEDICO", idMedico);
        params.put("P_FECHA_HORA_INICIO", Timestamp.valueOf(inicio));
        params.put("P_FECHA_HORA_FIN", Timestamp.valueOf(fin));

        Map<String, Object> out = call.execute(params);
        return ((BigDecimal) out.get("P_ID_AGENDA")).longValue();
    }

    public void cancelarBloqueAgenda(Long idAgenda, Long idMedico) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_CITAS")
                .withProcedureName("PRC_CANCELAR_BLOQUE_AGENDA")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_AGENDA", Types.NUMERIC),
                        new SqlParameter("P_ID_MEDICO", Types.NUMERIC)
                );

        Map<String, Object> params = new HashMap<>();
        params.put("P_ID_AGENDA", idAgenda);
        params.put("P_ID_MEDICO", idMedico);

        call.execute(params);
    }
}
