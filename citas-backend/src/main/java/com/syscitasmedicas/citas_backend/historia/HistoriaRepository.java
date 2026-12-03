package com.syscitasmedicas.citas_backend.historia;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlOutParameter;
import org.springframework.jdbc.core.SqlParameter;
import org.springframework.jdbc.core.simple.SimpleJdbcCall;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class HistoriaRepository {

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    public HistoriaRepository(JdbcTemplate jdbcTemplate, DataSource dataSource) {
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
    }

    /**
     * Consulta TBL_HISTORIAS_CLINICAS aplicando la política de seguridad VPD (HU07)
     * mediante CLIENT_IDENTIFIER sobre el pool HikariCP.
     */
    public List<HistoriaDTO> findHistorias(String usuario) {
        return jdbcTemplate.execute((ConnectionCallback<List<HistoriaDTO>>) conn -> {
            boolean identifierSet = false;
            try {
                if (usuario != null && !usuario.trim().isEmpty()) {
                    try (CallableStatement cs = conn.prepareCall("{call DBMS_SESSION.SET_IDENTIFIER(?)}")) {
                        cs.setString(1, usuario.trim());
                        cs.execute();
                        identifierSet = true;
                    }
                }

                String sql = """
                        SELECT h.ID_HISTORIA,
                               h.ID_CITA,
                               c.ID_MEDICO,
                               h.DIAGNOSTICO,
                               h.NOTAS_MEDICAS AS NOTAS,
                               TO_CHAR(c.FECHA_HORA_INICIO, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_CITA,
                               p.ID_PACIENTE,
                               p.NOMBRES || ' ' || p.APELLIDOS AS NOMBRE_PACIENTE,
                               m.NOMBRES || ' ' || m.APELLIDOS AS NOMBRE_MEDICO,
                               u.USUARIO AS MEDICO_USUARIO,
                               CASE
                                   WHEN p_tdoc.DESCRIPCION LIKE '[%]%'
                                       THEN SUBSTR(p_tdoc.DESCRIPCION, 2, INSTR(p_tdoc.DESCRIPCION, ']') - 2) || ' ' || COALESCE(u_pac.NUMERO_DOCUMENTO, u_pac.USUARIO)
                                   ELSE COALESCE(u_pac.NUMERO_DOCUMENTO, u_pac.USUARIO)
                               END AS DOCUMENTO_PACIENTE,
                               e.NOMBRE AS ESPECIALIDAD,
                               p_gen.VALOR AS GENERO_PACIENTE,
                               CASE
                                   WHEN p.FECHA_NACIMIENTO IS NOT NULL
                                       THEN TRUNC(MONTHS_BETWEEN(SYSDATE, p.FECHA_NACIMIENTO) / 12)
                                   ELSE NULL
                               END AS EDAD_PACIENTE
                        FROM TBL_HISTORIAS_CLINICAS h
                        JOIN TBL_CITAS c ON h.ID_CITA = c.ID_CITA
                        JOIN TBL_PACIENTES p ON c.ID_PACIENTE = p.ID_PACIENTE
                        JOIN TBL_USUARIOS u_pac ON p.ID_USUARIO = u_pac.ID_USUARIO
                        LEFT JOIN TBL_PARAMETROS p_tdoc ON u_pac.ID_TIPO_DOCUMENTO = p_tdoc.ID_PARAMETRO
                        LEFT JOIN TBL_PARAMETROS p_gen ON p.ID_GENERO = p_gen.ID_PARAMETRO
                        JOIN TBL_MEDICOS m ON c.ID_MEDICO = m.ID_MEDICO
                        JOIN TBL_ESPECIALIDADES e ON m.ID_ESPECIALIDAD = e.ID_ESPECIALIDAD
                        JOIN TBL_USUARIOS u ON m.ID_USUARIO = u.ID_USUARIO
                        ORDER BY h.ID_HISTORIA DESC
                        """;

                try (PreparedStatement ps = conn.prepareStatement(sql);
                     ResultSet rs = ps.executeQuery()) {
                    List<HistoriaDTO> list = new ArrayList<>();
                    while (rs.next()) {
                        Integer edad = rs.getObject("EDAD_PACIENTE") != null
                                ? rs.getInt("EDAD_PACIENTE")
                                : null;
                        list.add(new HistoriaDTO(
                                rs.getLong("ID_HISTORIA"),
                                rs.getLong("ID_CITA"),
                                rs.getLong("ID_MEDICO"),
                                rs.getString("DIAGNOSTICO"),
                                rs.getString("NOTAS"),
                                rs.getString("FECHA_CITA"),
                                rs.getLong("ID_PACIENTE"),
                                rs.getString("NOMBRE_PACIENTE"),
                                rs.getString("NOMBRE_MEDICO"),
                                rs.getString("MEDICO_USUARIO"),
                                rs.getString("DOCUMENTO_PACIENTE"),
                                rs.getString("ESPECIALIDAD"),
                                rs.getString("GENERO_PACIENTE"),
                                edad
                        ));
                    }
                    return list;
                }
            } finally {
                if (identifierSet) {
                    try (CallableStatement cs = conn.prepareCall("{call DBMS_SESSION.CLEAR_IDENTIFIER}")) {
                        cs.execute();
                    } catch (Exception ignored) {
                    }
                }
            }
        });
    }

    public Optional<Long> findIdHistoriaByCita(Long idCita) {
        List<Long> ids = jdbcTemplate.query(
                "SELECT ID_HISTORIA FROM TBL_HISTORIAS_CLINICAS WHERE ID_CITA = ?",
                (rs, rowNum) -> rs.getLong("ID_HISTORIA"),
                idCita
        );
        return ids.stream().findFirst();
    }

    public Optional<Long> findMedicoIdByCita(Long idCita) {
        List<Long> ids = jdbcTemplate.query(
                "SELECT ID_MEDICO FROM TBL_CITAS WHERE ID_CITA = ?",
                (rs, rowNum) -> rs.getLong("ID_MEDICO"),
                idCita
        );
        return ids.stream().findFirst();
    }

    /**
     * PKG_HISTORIA.PRC_REGISTRAR_CONSULTA
     */
    public Long registrarConsulta(Long idCita, Long idMedico, String diagnostico, String notas) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_HISTORIA")
                .withProcedureName("PRC_REGISTRAR_CONSULTA")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_CITA", Types.NUMERIC),
                        new SqlParameter("P_ID_MEDICO", Types.NUMERIC),
                        new SqlParameter("P_DIAGNOSTICO", Types.VARCHAR),
                        new SqlParameter("P_NOTAS", Types.VARCHAR),
                        new SqlOutParameter("P_ID_HISTORIA", Types.NUMERIC)
                );

        Map<String, Object> params = new HashMap<>();
        params.put("P_ID_CITA", idCita);
        params.put("P_ID_MEDICO", idMedico);
        params.put("P_DIAGNOSTICO", diagnostico);
        params.put("P_NOTAS", notas);

        Map<String, Object> out = call.execute(params);
        Object idOut = out.get("P_ID_HISTORIA");
        return idOut != null ? ((BigDecimal) idOut).longValue() : null;
    }

    /**
     * PKG_HISTORIA.PRC_ACTUALIZAR_HISTORIA (dispara TRG_AUDIT_HISTORIA - HU08)
     */
    public void actualizarHistoria(Long idHistoria, Long idMedico, String diagnostico, String notas) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_HISTORIA")
                .withProcedureName("PRC_ACTUALIZAR_HISTORIA")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_HISTORIA", Types.NUMERIC),
                        new SqlParameter("P_ID_MEDICO", Types.NUMERIC),
                        new SqlParameter("P_DIAGNOSTICO", Types.VARCHAR),
                        new SqlParameter("P_NOTAS", Types.VARCHAR)
                );

        Map<String, Object> params = new HashMap<>();
        params.put("P_ID_HISTORIA", idHistoria);
        params.put("P_ID_MEDICO", idMedico);
        params.put("P_DIAGNOSTICO", diagnostico);
        params.put("P_NOTAS", notas);

        call.execute(params);
    }

    /**
     * PKG_HISTORIA.PRC_EMITIR_INCAPACIDAD
     */
    public Long emitirIncapacidad(Long idHistoria, Long idMedico, LocalDate fechaInicio, LocalDate fechaFin, String motivo) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_HISTORIA")
                .withProcedureName("PRC_EMITIR_INCAPACIDAD")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_HISTORIA", Types.NUMERIC),
                        new SqlParameter("P_ID_MEDICO", Types.NUMERIC),
                        new SqlParameter("P_FECHA_INICIO", Types.DATE),
                        new SqlParameter("P_FECHA_FIN", Types.DATE),
                        new SqlParameter("P_MOTIVO", Types.VARCHAR),
                        new SqlOutParameter("P_ID_INCAPACIDAD", Types.NUMERIC)
                );

        Map<String, Object> params = new HashMap<>();
        params.put("P_ID_HISTORIA", idHistoria);
        params.put("P_ID_MEDICO", idMedico);
        params.put("P_FECHA_INICIO", java.sql.Date.valueOf(fechaInicio));
        params.put("P_FECHA_FIN", java.sql.Date.valueOf(fechaFin));
        params.put("P_MOTIVO", motivo);

        Map<String, Object> out = call.execute(params);
        return ((BigDecimal) out.get("P_ID_INCAPACIDAD")).longValue();
    }

    public List<IncapacidadDTO> findIncapacidades(Long idPacienteFiltro, Long idMedicoFiltro) {
        StringBuilder sql = new StringBuilder("""
                SELECT i.ID_INCAPACIDAD,
                       i.ID_HISTORIA,
                       h.ID_CITA,
                       TO_CHAR(i.FECHA_INICIO, 'YYYY-MM-DD') AS FECHA_INICIO,
                       TO_CHAR(i.FECHA_FIN, 'YYYY-MM-DD') AS FECHA_FIN,
                       i.MOTIVO,
                       p.NOMBRES || ' ' || p.APELLIDOS AS NOMBRE_PACIENTE,
                       m.NOMBRES || ' ' || m.APELLIDOS AS NOMBRE_MEDICO
                FROM TBL_INCAPACIDADES i
                JOIN TBL_HISTORIAS_CLINICAS h ON i.ID_HISTORIA = h.ID_HISTORIA
                JOIN TBL_CITAS c ON h.ID_CITA = c.ID_CITA
                JOIN TBL_PACIENTES p ON c.ID_PACIENTE = p.ID_PACIENTE
                JOIN TBL_MEDICOS m ON c.ID_MEDICO = m.ID_MEDICO
                WHERE 1 = 1
                """);

        List<Object> params = new ArrayList<>();
        if (idPacienteFiltro != null) {
            sql.append(" AND c.ID_PACIENTE = ?");
            params.add(idPacienteFiltro);
        }
        if (idMedicoFiltro != null) {
            sql.append(" AND c.ID_MEDICO = ?");
            params.add(idMedicoFiltro);
        }
        sql.append(" ORDER BY i.ID_INCAPACIDAD DESC");

        return jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new IncapacidadDTO(
                rs.getLong("ID_INCAPACIDAD"),
                rs.getLong("ID_HISTORIA"),
                rs.getLong("ID_CITA"),
                rs.getString("FECHA_INICIO"),
                rs.getString("FECHA_FIN"),
                rs.getString("MOTIVO"),
                rs.getString("NOMBRE_PACIENTE"),
                rs.getString("NOMBRE_MEDICO")
        ), params.toArray());
    }
}
