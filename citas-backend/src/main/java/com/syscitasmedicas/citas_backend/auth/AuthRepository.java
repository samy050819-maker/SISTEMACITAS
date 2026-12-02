package com.syscitasmedicas.citas_backend.auth;

import com.syscitasmedicas.citas_backend.auth.dto.RegisterPacienteRequest;
import com.syscitasmedicas.citas_backend.auth.dto.RegisterStaffRequest;
import com.syscitasmedicas.citas_backend.auth.dto.UsuarioAdminDTO;
import com.syscitasmedicas.citas_backend.security.RoleMapper;
import com.syscitasmedicas.citas_backend.security.UserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlOutParameter;
import org.springframework.jdbc.core.SqlParameter;
import org.springframework.jdbc.core.simple.SimpleJdbcCall;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class AuthRepository {

    public record UserAuthRecord(UserPrincipal principal, String encodedPassword) {}

    private static final String BASE_USER_SELECT = """
            SELECT u.ID_USUARIO,
                   u.USUARIO,
                   u.CONTRASENA,
                   u.ID_ENTIDAD,
                   u.ID_ESTADO,
                   u.ID_TIPO_DOCUMENTO,
                   p_tdoc.VALOR AS TIPO_DOCUMENTO,
                   u.NUMERO_DOCUMENTO,
                   CASE u.ID_ENTIDAD
                       WHEN 101 THEN pac.ID_PACIENTE
                       WHEN 102 THEN med.ID_MEDICO
                       WHEN 103 THEN far.ID_FARMACEUTICO
                       WHEN 105 THEN rec.ID_RECEPCIONISTA
                       ELSE u.ID_USUARIO
                   END AS ID_PERFIL,
                   CASE u.ID_ENTIDAD
                       WHEN 101 THEN pac.NOMBRES || ' ' || pac.APELLIDOS
                       WHEN 102 THEN med.NOMBRES || ' ' || med.APELLIDOS
                       WHEN 103 THEN far.NOMBRES || ' ' || far.APELLIDOS
                       WHEN 105 THEN rec.NOMBRES || ' ' || rec.APELLIDOS
                       ELSE 'Administrador (' || u.USUARIO || ')'
                   END AS NOMBRE_COMPLETO,
                   COALESCE(pac.CORREO, med.CORREO, far.CORREO, rec.CORREO) AS CORREO,
                   COALESCE(pac.TELEFONO, med.TELEFONO, far.TELEFONO, rec.TELEFONO) AS TELEFONO
            FROM TBL_USUARIOS u
            LEFT JOIN TBL_PARAMETROS p_tdoc ON u.ID_TIPO_DOCUMENTO = p_tdoc.ID_PARAMETRO
            LEFT JOIN TBL_PACIENTES pac ON u.ID_USUARIO = pac.ID_USUARIO
            LEFT JOIN TBL_MEDICOS med ON u.ID_USUARIO = med.ID_USUARIO
            LEFT JOIN TBL_FARMACEUTICOS far ON u.ID_USUARIO = far.ID_USUARIO
            LEFT JOIN TBL_RECEPCIONISTAS rec ON u.ID_USUARIO = rec.ID_USUARIO
            """;

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    public AuthRepository(JdbcTemplate jdbcTemplate, DataSource dataSource) {
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
    }

    public Optional<UserAuthRecord> findByLoginIdentifier(String identificador, Long idTipoDocumento) {
        if (identificador == null || identificador.isBlank()) {
            return Optional.empty();
        }
        String trimmed = identificador.trim();
        List<UserAuthRecord> results;
        if (idTipoDocumento != null) {
            String sql = BASE_USER_SELECT + " WHERE u.ID_TIPO_DOCUMENTO = ? AND UPPER(u.NUMERO_DOCUMENTO) = UPPER(?)";
            results = jdbcTemplate.query(sql, (rs, rowNum) -> mapAuthRecord(rs), idTipoDocumento, trimmed);
        } else {
            String sql = BASE_USER_SELECT + " WHERE UPPER(u.USUARIO) = UPPER(?) OR UPPER(u.NUMERO_DOCUMENTO) = UPPER(?)";
            results = jdbcTemplate.query(sql, (rs, rowNum) -> mapAuthRecord(rs), trimmed, trimmed);
        }
        if (results.isEmpty()) {
            return Optional.empty();
        }
        if (results.size() > 1) {
            throw new IllegalStateException("Existen múltiples usuarios con ese número de documento. Seleccione el tipo de documento o use su nombre de usuario.");
        }
        return Optional.of(results.get(0));
    }

    public Optional<UserPrincipal> findByUsername(String usuario) {
        String sql = BASE_USER_SELECT + " WHERE UPPER(u.USUARIO) = UPPER(?)";
        List<UserAuthRecord> results = jdbcTemplate.query(sql, (rs, rowNum) -> mapAuthRecord(rs), usuario);
        return results.stream().findFirst().map(UserAuthRecord::principal);
    }

    public Map<String, Long> registrarPaciente(RegisterPacienteRequest req, String encodedPassword) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_USUARIOS")
                .withProcedureName("PRC_REGISTRAR_PACIENTE")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_TIPO_DOCUMENTO", Types.NUMERIC),
                        new SqlParameter("P_NUMERO_DOCUMENTO", Types.VARCHAR),
                        new SqlParameter("P_USUARIO", Types.VARCHAR),
                        new SqlParameter("P_CONTRASENA", Types.VARCHAR),
                        new SqlParameter("P_NOMBRES", Types.VARCHAR),
                        new SqlParameter("P_APELLIDOS", Types.VARCHAR),
                        new SqlParameter("P_FECHA_NACIMIENTO", Types.DATE),
                        new SqlParameter("P_GRUPO_SANGUINEO", Types.VARCHAR),
                        new SqlParameter("P_ID_GENERO", Types.NUMERIC),
                        new SqlParameter("P_CORREO", Types.VARCHAR),
                        new SqlParameter("P_TELEFONO", Types.VARCHAR),
                        new SqlOutParameter("P_ID_USUARIO", Types.NUMERIC),
                        new SqlOutParameter("P_ID_PACIENTE", Types.NUMERIC)
                );

        java.sql.Date fechaNac = null;
        if (req.getFechaNacimiento() != null && !req.getFechaNacimiento().isBlank()) {
            fechaNac = java.sql.Date.valueOf(LocalDate.parse(req.getFechaNacimiento().trim()));
        }

        Map<String, Object> params = new HashMap<>();
        params.put("P_ID_TIPO_DOCUMENTO", req.getIdTipoDocumento());
        params.put("P_NUMERO_DOCUMENTO", req.getNumeroDocumento());
        params.put("P_USUARIO", req.getUsuario());
        params.put("P_CONTRASENA", encodedPassword);
        params.put("P_NOMBRES", req.getNombres());
        params.put("P_APELLIDOS", req.getApellidos());
        params.put("P_FECHA_NACIMIENTO", fechaNac);
        params.put("P_GRUPO_SANGUINEO", req.getGrupoSanguineo());
        params.put("P_ID_GENERO", req.getIdGenero());
        params.put("P_CORREO", req.getCorreo());
        params.put("P_TELEFONO", req.getTelefono());

        Map<String, Object> out = call.execute(params);
        Long idUsuario = ((BigDecimal) out.get("P_ID_USUARIO")).longValue();
        Long idPaciente = ((BigDecimal) out.get("P_ID_PACIENTE")).longValue();
        return Map.of("idUsuario", idUsuario, "idPaciente", idPaciente);
    }

    public Map<String, Long> registrarStaff(RegisterStaffRequest req, String encodedPassword) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_USUARIOS")
                .withProcedureName("PRC_REGISTRAR_STAFF")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_ENTIDAD", Types.NUMERIC),
                        new SqlParameter("P_ID_TIPO_DOCUMENTO", Types.NUMERIC),
                        new SqlParameter("P_NUMERO_DOCUMENTO", Types.VARCHAR),
                        new SqlParameter("P_USUARIO", Types.VARCHAR),
                        new SqlParameter("P_CONTRASENA", Types.VARCHAR),
                        new SqlParameter("P_NOMBRES", Types.VARCHAR),
                        new SqlParameter("P_APELLIDOS", Types.VARCHAR),
                        new SqlParameter("P_TELEFONO", Types.VARCHAR),
                        new SqlParameter("P_CORREO", Types.VARCHAR),
                        new SqlParameter("P_TARJETA_PROFESIONAL", Types.VARCHAR),
                        new SqlParameter("P_ID_ESPECIALIDAD", Types.NUMERIC),
                        new SqlOutParameter("P_ID_USUARIO", Types.NUMERIC),
                        new SqlOutParameter("P_ID_PERFIL", Types.NUMERIC)
                );

        Map<String, Object> params = new HashMap<>();
        params.put("P_ID_ENTIDAD", req.getIdEntidad());
        params.put("P_ID_TIPO_DOCUMENTO", req.getIdTipoDocumento());
        params.put("P_NUMERO_DOCUMENTO", req.getNumeroDocumento());
        params.put("P_USUARIO", req.getUsuario());
        params.put("P_CONTRASENA", encodedPassword);
        params.put("P_NOMBRES", req.getNombres());
        params.put("P_APELLIDOS", req.getApellidos());
        params.put("P_TELEFONO", req.getTelefono());
        params.put("P_CORREO", req.getCorreo());
        params.put("P_TARJETA_PROFESIONAL", req.getTarjetaProfesional());
        params.put("P_ID_ESPECIALIDAD", req.getIdEspecialidad());

        Map<String, Object> out = call.execute(params);
        Long idUsuario = ((BigDecimal) out.get("P_ID_USUARIO")).longValue();
        Long idPerfil = ((BigDecimal) out.get("P_ID_PERFIL")).longValue();
        return Map.of("idUsuario", idUsuario, "idPerfil", idPerfil);
    }

    public void cambiarEstadoUsuario(Long idUsuario, Long idEstado) {
        SimpleJdbcCall call = new SimpleJdbcCall(dataSource)
                .withSchemaName("SISTEMACITASMEDICAS")
                .withCatalogName("PKG_USUARIOS")
                .withProcedureName("PRC_CAMBIAR_ESTADO_USUARIO")
                .withoutProcedureColumnMetaDataAccess()
                .declareParameters(
                        new SqlParameter("P_ID_USUARIO", Types.NUMERIC),
                        new SqlParameter("P_ID_ESTADO", Types.NUMERIC)
                );

        call.execute(Map.of(
                "P_ID_USUARIO", idUsuario,
                "P_ID_ESTADO", idEstado
        ));
    }

    public List<UsuarioAdminDTO> findAllUsuarios(Long idEntidad) {
        String sql = """
                SELECT u.ID_USUARIO,
                       u.USUARIO,
                       u.ID_ENTIDAD,
                       p_ent.VALOR AS ROL,
                       u.ID_ESTADO,
                       p_est.VALOR AS ESTADO,
                       u.ID_TIPO_DOCUMENTO,
                       p_tdoc.VALOR AS TIPO_DOCUMENTO,
                       u.NUMERO_DOCUMENTO,
                       CASE u.ID_ENTIDAD
                           WHEN 101 THEN pac.NOMBRES || ' ' || pac.APELLIDOS
                           WHEN 102 THEN med.NOMBRES || ' ' || med.APELLIDOS
                           WHEN 103 THEN far.NOMBRES || ' ' || far.APELLIDOS
                           WHEN 105 THEN rec.NOMBRES || ' ' || rec.APELLIDOS
                           ELSE 'Administrador (' || u.USUARIO || ')'
                       END AS NOMBRE_COMPLETO,
                       COALESCE(pac.CORREO, med.CORREO, far.CORREO, rec.CORREO) AS CORREO,
                       COALESCE(pac.TELEFONO, med.TELEFONO, far.TELEFONO, rec.TELEFONO) AS TELEFONO,
                       TO_CHAR(u.FECHA_CREACION, 'YYYY-MM-DD') AS FECHA_CREACION
                FROM TBL_USUARIOS u
                JOIN TBL_PARAMETROS p_ent ON u.ID_ENTIDAD = p_ent.ID_PARAMETRO
                JOIN TBL_PARAMETROS p_est ON u.ID_ESTADO = p_est.ID_PARAMETRO
                LEFT JOIN TBL_PARAMETROS p_tdoc ON u.ID_TIPO_DOCUMENTO = p_tdoc.ID_PARAMETRO
                LEFT JOIN TBL_PACIENTES pac ON u.ID_USUARIO = pac.ID_USUARIO
                LEFT JOIN TBL_MEDICOS med ON u.ID_USUARIO = med.ID_USUARIO
                LEFT JOIN TBL_FARMACEUTICOS far ON u.ID_USUARIO = far.ID_USUARIO
                LEFT JOIN TBL_RECEPCIONISTAS rec ON u.ID_USUARIO = rec.ID_USUARIO
                """ + (idEntidad != null ? " WHERE u.ID_ENTIDAD = ? " : "") + """
                ORDER BY u.ID_USUARIO DESC
                """;

        if (idEntidad != null) {
            return jdbcTemplate.query(sql, (rs, rowNum) -> mapAdminDTO(rs), idEntidad);
        }
        return jdbcTemplate.query(sql, (rs, rowNum) -> mapAdminDTO(rs));
    }

    private UserAuthRecord mapAuthRecord(ResultSet rs) throws SQLException {
        Long idEntidad = rs.getLong("ID_ENTIDAD");
        Long idTipoDoc = rs.getObject("ID_TIPO_DOCUMENTO") != null ? rs.getLong("ID_TIPO_DOCUMENTO") : null;
        Long idPerfil = rs.getObject("ID_PERFIL") != null ? rs.getLong("ID_PERFIL") : null;
        UserPrincipal principal = new UserPrincipal(
                rs.getLong("ID_USUARIO"),
                rs.getString("USUARIO"),
                idEntidad,
                RoleMapper.toRoleName(idEntidad),
                rs.getLong("ID_ESTADO"),
                idTipoDoc,
                rs.getString("TIPO_DOCUMENTO"),
                rs.getString("NUMERO_DOCUMENTO"),
                idPerfil,
                rs.getString("NOMBRE_COMPLETO"),
                rs.getString("CORREO"),
                rs.getString("TELEFONO")
        );
        return new UserAuthRecord(principal, rs.getString("CONTRASENA"));
    }

    private UsuarioAdminDTO mapAdminDTO(ResultSet rs) throws SQLException {
        return new UsuarioAdminDTO(
                rs.getLong("ID_USUARIO"),
                rs.getString("USUARIO"),
                rs.getLong("ID_ENTIDAD"),
                rs.getString("ROL"),
                rs.getLong("ID_ESTADO"),
                rs.getString("ESTADO"),
                rs.getObject("ID_TIPO_DOCUMENTO") != null ? rs.getLong("ID_TIPO_DOCUMENTO") : null,
                rs.getString("TIPO_DOCUMENTO"),
                rs.getString("NUMERO_DOCUMENTO"),
                rs.getString("NOMBRE_COMPLETO"),
                rs.getString("CORREO"),
                rs.getString("TELEFONO"),
                rs.getString("FECHA_CREACION")
        );
    }
}
