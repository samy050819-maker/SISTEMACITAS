package com.syscitasmedicas.citas_backend.auditoria;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlOutParameter;
import org.springframework.jdbc.core.SqlParameter;
import org.springframework.jdbc.core.simple.SimpleJdbcCall;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Types;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class AuditoriaRepository {

    private final SimpleJdbcCall listarAuditoriaCall;

    private static final RowMapper<AuditoriaDTO> rowMapper = (rs, rowNum) -> new AuditoriaDTO(
            rs.getLong("ID_LOG"),
            rs.getString("USUARIO_ORACLE"),
            rs.getString("ACCION"),
            rs.getString("TABLA_AFECTADA"),
            rs.getString("DETALLES"),
            rs.getString("FECHA_HORA")
    );

    public AuditoriaRepository(DataSource dataSource) {
        this.listarAuditoriaCall = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_CONSULTAS")
                .withProcedureName("PRC_LISTAR_AUDITORIA")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ACCION", Types.VARCHAR),
                        new SqlParameter("P_TABLA_AFECTADA", Types.VARCHAR),
                        new SqlParameter("P_FECHA_INICIO", Types.DATE),
                        new SqlParameter("P_FECHA_FIN", Types.DATE),
                        new SqlParameter("P_SOLO_ALERTA_STOCK", Types.NUMERIC),
                        new SqlOutParameter("P_CURSOR", Types.REF_CURSOR, rowMapper)
                );
    }

    @SuppressWarnings("unchecked")
    public List<AuditoriaDTO> findAll(String accion, String tablaAfectada, LocalDate fechaInicio, LocalDate fechaFin) {
        Map<String, Object> params = new HashMap<>();
        params.put("P_ACCION", (accion != null && !accion.isBlank()) ? accion.trim() : null);
        params.put("P_TABLA_AFECTADA", (tablaAfectada != null && !tablaAfectada.isBlank()) ? tablaAfectada.trim() : null);
        params.put("P_FECHA_INICIO", fechaInicio != null ? java.sql.Date.valueOf(fechaInicio) : null);
        params.put("P_FECHA_FIN", fechaFin != null ? java.sql.Date.valueOf(fechaFin) : null);
        params.put("P_SOLO_ALERTA_STOCK", 0);

        Map<String, Object> out = listarAuditoriaCall.execute(params);
        List<AuditoriaDTO> list = (List<AuditoriaDTO>) out.get("P_CURSOR");
        return list != null ? list : List.of();
    }

    @SuppressWarnings("unchecked")
    public List<AuditoriaDTO> findAlertasStock() {
        Map<String, Object> params = new HashMap<>();
        params.put("P_ACCION", null);
        params.put("P_TABLA_AFECTADA", null);
        params.put("P_FECHA_INICIO", null);
        params.put("P_FECHA_FIN", null);
        params.put("P_SOLO_ALERTA_STOCK", 1);

        Map<String, Object> out = listarAuditoriaCall.execute(params);
        List<AuditoriaDTO> list = (List<AuditoriaDTO>) out.get("P_CURSOR");
        return list != null ? list : List.of();
    }
}
