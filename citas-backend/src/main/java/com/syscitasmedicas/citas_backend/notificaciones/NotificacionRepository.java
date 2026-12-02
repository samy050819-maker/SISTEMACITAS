package com.syscitasmedicas.citas_backend.notificaciones;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlOutParameter;
import org.springframework.jdbc.core.SqlParameter;
import org.springframework.jdbc.core.simple.SimpleJdbcCall;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Types;
import java.util.List;
import java.util.Map;

@Repository
public class NotificacionRepository {

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    public NotificacionRepository(DataSource dataSource, JdbcTemplate jdbcTemplate) {
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
    }

    @SuppressWarnings("unchecked")
    public List<NotificacionDTO> obtenerNotificacionesPorRol(Long idEntidad, Long idPerfil) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_NOTIFICACIONES")
                .withProcedureName("PRC_OBTENER_NOTIFICACIONES")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_ENTIDAD", Types.NUMERIC),
                        new SqlParameter("P_ID_PERFIL", Types.NUMERIC),
                        new SqlOutParameter("P_CURSOR", Types.REF_CURSOR, (rs, rowNum) -> new NotificacionDTO(
                                rs.getObject("ID_REF") != null ? rs.getLong("ID_REF") : null,
                                rs.getString("TIPO"),
                                rs.getString("SEVERIDAD"),
                                rs.getString("TITULO"),
                                rs.getString("MENSAJE"),
                                rs.getString("RUTA_DESTINO"),
                                rs.getString("FECHA_HORA")
                        ))
                );

        Map<String, Object> out = call.execute(Map.of(
                "P_ID_ENTIDAD", idEntidad != null ? idEntidad : 0L,
                "P_ID_PERFIL", idPerfil != null ? idPerfil : 0L
        ));
        List<NotificacionDTO> lista = (List<NotificacionDTO>) out.get("P_CURSOR");
        return lista != null ? lista : List.of();
    }

    public int contarStockCritico() {
        Integer cnt = jdbcTemplate.queryForObject(
                "SELECT SISTEMACITASMEDICAS.PKG_NOTIFICACIONES.FN_CONTAR_STOCK_CRITICO FROM DUAL",
                Integer.class
        );
        return cnt != null ? cnt : 0;
    }

    public int contarRecetasPendientes() {
        Integer cnt = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SISTEMACITASMEDICAS.TBL_RECETAS_MEDICAS WHERE ID_ESTADO IN (601, 602)",
                Integer.class
        );
        return cnt != null ? cnt : 0;
    }
}
