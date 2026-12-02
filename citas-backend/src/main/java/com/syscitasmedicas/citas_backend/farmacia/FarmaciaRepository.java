package com.syscitasmedicas.citas_backend.farmacia;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlOutParameter;
import org.springframework.jdbc.core.SqlParameter;
import org.springframework.jdbc.core.simple.SimpleJdbcCall;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Types;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class FarmaciaRepository {

    private static final String RECETAS_BASE_SQL = """
            SELECT r.ID_RECETA,
                   r.ID_HISTORIA,
                   h.ID_CITA,
                   TO_CHAR(r.FECHA_EMISION, 'YYYY-MM-DD') AS FECHA_EMISION,
                   r.ID_ESTADO AS ID_ESTADO_RECETA,
                   p_est.VALOR AS ESTADO_RECETA,
                   p.NOMBRES || ' ' || p.APELLIDOS AS NOMBRE_PACIENTE,
                   m.NOMBRES || ' ' || m.APELLIDOS AS NOMBRE_MEDICO,
                   d.ID_DETALLE,
                   d.ID_MEDICAMENTO,
                   med.NOMBRE AS NOMBRE_MEDICAMENTO,
                   d.CANTIDAD AS CANTIDAD_RECETADA,
                   d.CANTIDAD_PENDIENTE,
                   d.DESCRIPCION_USO,
                   p_det.VALOR AS ESTADO_DETALLE,
                   NVL(stk.STOCK_DISPONIBLE, 0) AS STOCK_DISPONIBLE
            FROM TBL_RECETAS_MEDICAS r
            JOIN TBL_PARAMETROS p_est ON r.ID_ESTADO = p_est.ID_PARAMETRO
            JOIN TBL_HISTORIAS_CLINICAS h ON r.ID_HISTORIA = h.ID_HISTORIA
            JOIN TBL_CITAS c ON h.ID_CITA = c.ID_CITA
            JOIN TBL_PACIENTES p ON c.ID_PACIENTE = p.ID_PACIENTE
            JOIN TBL_MEDICOS m ON c.ID_MEDICO = m.ID_MEDICO
            LEFT JOIN TBL_DETALLES_RECETAS d ON r.ID_RECETA = d.ID_RECETA
            LEFT JOIN TBL_MEDICAMENTOS med ON d.ID_MEDICAMENTO = med.ID_MEDICAMENTO
            LEFT JOIN TBL_PARAMETROS p_det ON d.ID_ESTADO = p_det.ID_PARAMETRO
            LEFT JOIN TBL_STOCK_FARMACIA stk ON d.ID_MEDICAMENTO = stk.ID_MEDICAMENTO
            """;

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    public FarmaciaRepository(JdbcTemplate jdbcTemplate, DataSource dataSource) {
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
    }

    private final RowMapper<MedicamentoDTO> medicamentoRowMapper = (rs, rowNum) -> {
        int stockDisp = rs.getInt("STOCK_DISPONIBLE");
        int stockMin = rs.getInt("STOCK_MINIMO");
        return new MedicamentoDTO(
                rs.getLong("ID_MEDICAMENTO"),
                rs.getInt("ID_TIPO_MEDICAMENTO"),
                rs.getString("CATEGORIA"),
                rs.getString("NOMBRE"),
                rs.getString("DESCRIPCION"),
                rs.getString("PRESENTACION"),
                stockDisp,
                stockMin,
                stockDisp < stockMin
        );
    };

    private final RowMapper<RecetaPendienteDTO> recetaRowMapper = (rs, rowNum) -> {
        Long idDetalle = rs.getObject("ID_DETALLE") != null ? rs.getLong("ID_DETALLE") : null;
        Long idMed = rs.getObject("ID_MEDICAMENTO") != null ? rs.getLong("ID_MEDICAMENTO") : null;
        Integer cant = rs.getObject("CANTIDAD_RECETADA") != null ? rs.getInt("CANTIDAD_RECETADA") : null;
        Integer cantPend = rs.getObject("CANTIDAD_PENDIENTE") != null ? rs.getInt("CANTIDAD_PENDIENTE") : null;
        Integer stockDisp = rs.getObject("STOCK_DISPONIBLE") != null ? rs.getInt("STOCK_DISPONIBLE") : null;
        return new RecetaPendienteDTO(
                rs.getLong("ID_RECETA"),
                rs.getLong("ID_HISTORIA"),
                rs.getObject("ID_CITA") != null ? rs.getLong("ID_CITA") : null,
                rs.getString("FECHA_EMISION"),
                rs.getLong("ID_ESTADO_RECETA"),
                rs.getString("ESTADO_RECETA"),
                rs.getString("NOMBRE_PACIENTE"),
                rs.getString("NOMBRE_MEDICO"),
                idDetalle,
                idMed,
                rs.getString("NOMBRE_MEDICAMENTO"),
                cant,
                cantPend,
                rs.getString("DESCRIPCION_USO"),
                rs.getString("ESTADO_DETALLE"),
                stockDisp
        );
    };

    public List<MedicamentoDTO> findMedicamentos() {
        String sql = """
                SELECT m.ID_MEDICAMENTO,
                       m.ID_TIPO_MEDICAMENTO,
                       tm.VALOR AS CATEGORIA,
                       m.NOMBRE,
                       m.DESCRIPCION,
                       m.PRESENTACION,
                       NVL(s.STOCK_DISPONIBLE, 0) AS STOCK_DISPONIBLE,
                       NVL(s.STOCK_MINIMO, 0) AS STOCK_MINIMO
                FROM TBL_MEDICAMENTOS m
                JOIN TBL_TIPOS_MEDICAMENTOS tm ON m.ID_TIPO_MEDICAMENTO = tm.ID_TIPO_MEDICAMENTO
                LEFT JOIN TBL_STOCK_FARMACIA s ON m.ID_MEDICAMENTO = s.ID_MEDICAMENTO
                ORDER BY m.NOMBRE
                """;
        return jdbcTemplate.query(sql, medicamentoRowMapper);
    }

    public List<RecetaPendienteDTO> findRecetasPendientes() {
        String sql = RECETAS_BASE_SQL + """
                WHERE r.ID_ESTADO IN (601, 602)
                ORDER BY r.ID_RECETA DESC, d.ID_DETALLE
                """;
        return jdbcTemplate.query(sql, recetaRowMapper);
    }

    public List<RecetaPendienteDTO> findRecetasOperacion(String filtro) {
        String whereClause = switch (filtro != null ? filtro.toUpperCase() : "PENDIENTES") {
            case "ALL", "TODOS" -> "WHERE r.ID_ESTADO IN (601, 602, 603)";
            case "PARCIALES" -> "WHERE r.ID_ESTADO = 602";
            case "COMPLETADAS" -> "WHERE r.ID_ESTADO = 603";
            case "EMITIDAS" -> "WHERE r.ID_ESTADO = 601";
            default -> "WHERE r.ID_ESTADO IN (601, 602)";
        };
        String sql = RECETAS_BASE_SQL + " " + whereClause + " ORDER BY r.ID_RECETA DESC, d.ID_DETALLE FETCH FIRST 150 ROWS ONLY";
        return jdbcTemplate.query(sql, recetaRowMapper);
    }

    public List<RecetaPendienteDTO> findRecetasByPaciente(Long idPaciente) {
        String sql = RECETAS_BASE_SQL + """
                WHERE c.ID_PACIENTE = ?
                ORDER BY r.ID_RECETA DESC, d.ID_DETALLE
                """;
        return jdbcTemplate.query(sql, recetaRowMapper, idPaciente);
    }

    public List<RecetaPendienteDTO> findRecetasByHistoria(Long idHistoria, Long idPacienteFiltro, Long idMedicoFiltro) {
        StringBuilder sql = new StringBuilder(RECETAS_BASE_SQL).append(" WHERE r.ID_HISTORIA = ?");
        if (idPacienteFiltro != null) {
            sql.append(" AND c.ID_PACIENTE = ?");
            return jdbcTemplate.query(sql.append(" ORDER BY r.ID_RECETA DESC, d.ID_DETALLE").toString(),
                    recetaRowMapper, idHistoria, idPacienteFiltro);
        }
        if (idMedicoFiltro != null) {
            sql.append(" AND c.ID_MEDICO = ?");
            return jdbcTemplate.query(sql.append(" ORDER BY r.ID_RECETA DESC, d.ID_DETALLE").toString(),
                    recetaRowMapper, idHistoria, idMedicoFiltro);
        }
        return jdbcTemplate.query(sql.append(" ORDER BY r.ID_RECETA DESC, d.ID_DETALLE").toString(),
                recetaRowMapper, idHistoria);
    }

    /**
     * PKG_FARMACIA.PRC_DISPENSAR_MEDICAMENTO
     */
    public void dispensarMedicamento(Long idReceta, Long idMedicamento, int cantidad, Long idFarmaceutico) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_FARMACIA")
                .withProcedureName("PRC_DISPENSAR_MEDICAMENTO")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_RECETA", Types.NUMERIC),
                        new SqlParameter("P_ID_MEDICAMENTO", Types.NUMERIC),
                        new SqlParameter("P_CANTIDAD", Types.NUMERIC),
                        new SqlParameter("P_ID_FARMACEUTICO", Types.NUMERIC)
                );

        Map<String, Object> params = new HashMap<>();
        params.put("P_ID_RECETA", idReceta);
        params.put("P_ID_MEDICAMENTO", idMedicamento);
        params.put("P_CANTIDAD", cantidad);
        params.put("P_ID_FARMACEUTICO", idFarmaceutico);

        call.execute(params);
    }

    /**
     * PKG_FARMACIA.PRC_CREAR_RECETA + PKG_FARMACIA.PRC_AGREGAR_DETALLE_RECETA (HU05)
     */
    public Long crearRecetaConDetalles(Long idHistoria, Long idMedico, List<CrearRecetaRequest.ItemRecetaRequest> items) {
        SimpleJdbcCall crearCall = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_FARMACIA")
                .withProcedureName("PRC_CREAR_RECETA")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_HISTORIA", Types.NUMERIC),
                        new SqlParameter("P_ID_MEDICO", Types.NUMERIC),
                        new SqlOutParameter("P_ID_RECETA", Types.NUMERIC)
                );

        Map<String, Object> crearParams = new HashMap<>();
        crearParams.put("P_ID_HISTORIA", idHistoria);
        crearParams.put("P_ID_MEDICO", idMedico);

        Map<String, Object> outReceta = crearCall.execute(crearParams);
        Long idReceta = ((BigDecimal) outReceta.get("P_ID_RECETA")).longValue();

        if (items != null && !items.isEmpty()) {
            SimpleJdbcCall detalleCall = new SimpleJdbcCall(dataSource)
                    .withSchemaName("SISTEMACITASMEDICAS")
                    .withCatalogName("PKG_FARMACIA")
                    .withProcedureName("PRC_AGREGAR_DETALLE_RECETA")
                    .withoutProcedureColumnMetaDataAccess()
                    .declareParameters(
                            new SqlParameter("P_ID_RECETA", Types.NUMERIC),
                            new SqlParameter("P_ID_MEDICAMENTO", Types.NUMERIC),
                            new SqlParameter("P_CANTIDAD", Types.NUMERIC),
                            new SqlParameter("P_DESCRIPCION_USO", Types.VARCHAR),
                            new SqlOutParameter("P_ID_DETALLE", Types.NUMERIC)
                    );

            for (CrearRecetaRequest.ItemRecetaRequest item : items) {
                Map<String, Object> itemParams = new HashMap<>();
                itemParams.put("P_ID_RECETA", idReceta);
                itemParams.put("P_ID_MEDICAMENTO", item.getIdMedicamento());
                itemParams.put("P_CANTIDAD", item.getCantidad());
                itemParams.put("P_DESCRIPCION_USO", item.getDescripcionUso());
                detalleCall.execute(itemParams);
            }
        }

        return idReceta;
    }

    /**
     * PKG_FARMACIA.PRC_REABASTECER_STOCK
     */
    public void reabastecerStock(Long idMedicamento, int cantidad) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_FARMACIA")
                .withProcedureName("PRC_REABASTECER_STOCK")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_MEDICAMENTO", Types.NUMERIC),
                        new SqlParameter("P_CANTIDAD", Types.NUMERIC)
                );

        call.execute(Map.of(
                "P_ID_MEDICAMENTO", idMedicamento,
                "P_CANTIDAD", cantidad
        ));
    }
}
