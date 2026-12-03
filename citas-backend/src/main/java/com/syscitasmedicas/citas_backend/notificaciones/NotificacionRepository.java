package com.syscitasmedicas.citas_backend.notificaciones;

import org.springframework.jdbc.core.SqlOutParameter;
import org.springframework.jdbc.core.SqlParameter;
import org.springframework.jdbc.core.simple.SimpleJdbcCall;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Types;
import java.util.List;
import java.util.Map;

@Repository
public class NotificacionRepository {

    private final SimpleJdbcCall obtenerNotificacionesCall;

    public NotificacionRepository(DataSource dataSource) {
        this.obtenerNotificacionesCall = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_NOTIFICACIONES")
                .withProcedureName("PRC_OBTENER_NOTIFICACIONES")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_ENTIDAD", Types.NUMERIC),
                        new SqlParameter("P_ID_PERFIL", Types.NUMERIC),
                        new SqlOutParameter("P_STOCK_CRITICO", Types.NUMERIC),
                        new SqlOutParameter("P_RECETAS_PENDIENTES", Types.NUMERIC),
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
    }

    @SuppressWarnings("unchecked")
    public NotificacionSummaryDTO obtenerResumenPorRol(Long idEntidad, Long idPerfil) {
        Map<String, Object> out = obtenerNotificacionesCall.execute(Map.of(
                "P_ID_ENTIDAD", idEntidad != null ? idEntidad : 0L,
                "P_ID_PERFIL", idPerfil != null ? idPerfil : 0L
        ));

        List<NotificacionDTO> items = (List<NotificacionDTO>) out.get("P_CURSOR");
        List<NotificacionDTO> safeItems = items != null ? items : List.of();
        int stockCritico = out.get("P_STOCK_CRITICO") != null
                ? ((BigDecimal) out.get("P_STOCK_CRITICO")).intValue()
                : 0;
        int recetasPendientes = out.get("P_RECETAS_PENDIENTES") != null
                ? ((BigDecimal) out.get("P_RECETAS_PENDIENTES")).intValue()
                : 0;

        return new NotificacionSummaryDTO(safeItems.size(), stockCritico, recetasPendientes, safeItems);
    }
}
