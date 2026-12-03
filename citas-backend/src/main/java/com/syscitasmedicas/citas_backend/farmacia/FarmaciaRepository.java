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

    private final DataSource dataSource;

    public FarmaciaRepository(DataSource dataSource) {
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

    @SuppressWarnings("unchecked")
    public List<MedicamentoDTO> findMedicamentos() {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_CONSULTAS")
                .withProcedureName("PRC_LISTAR_MEDICAMENTOS")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlOutParameter("P_CURSOR", Types.REF_CURSOR, medicamentoRowMapper)
                );

        Map<String, Object> out = call.execute();
        List<MedicamentoDTO> list = (List<MedicamentoDTO>) out.get("P_CURSOR");
        return list != null ? list : List.of();
    }

    public List<RecetaPendienteDTO> findRecetasPendientes() {
        return listarRecetasCursor("PENDIENTES", null, null, null);
    }

    public List<RecetaPendienteDTO> findRecetasOperacion(String filtro) {
        String f = (filtro != null && !filtro.isBlank()) ? filtro : "PENDIENTES";
        return listarRecetasCursor(f, null, null, null);
    }

    public List<RecetaPendienteDTO> findRecetasByPaciente(Long idPaciente) {
        return listarRecetasCursor(null, idPaciente, null, null);
    }

    public List<RecetaPendienteDTO> findRecetasByHistoria(Long idHistoria, Long idPacienteFiltro, Long idMedicoFiltro) {
        return listarRecetasCursor(null, idPacienteFiltro, idMedicoFiltro, idHistoria);
    }

    @SuppressWarnings("unchecked")
    private List<RecetaPendienteDTO> listarRecetasCursor(
            String filtro, Long idPaciente, Long idMedico, Long idHistoria) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_CONSULTAS")
                .withProcedureName("PRC_LISTAR_RECETAS")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_FILTRO", Types.VARCHAR),
                        new SqlParameter("P_ID_PACIENTE", Types.NUMERIC),
                        new SqlParameter("P_ID_MEDICO", Types.NUMERIC),
                        new SqlParameter("P_ID_HISTORIA", Types.NUMERIC),
                        new SqlOutParameter("P_CURSOR", Types.REF_CURSOR, recetaRowMapper)
                );

        Map<String, Object> params = new HashMap<>();
        params.put("P_FILTRO", filtro);
        params.put("P_ID_PACIENTE", idPaciente);
        params.put("P_ID_MEDICO", idMedico);
        params.put("P_ID_HISTORIA", idHistoria);

        Map<String, Object> out = call.execute(params);
        List<RecetaPendienteDTO> list = (List<RecetaPendienteDTO>) out.get("P_CURSOR");
        return list != null ? list : List.of();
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
