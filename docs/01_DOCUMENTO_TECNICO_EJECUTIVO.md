# Documento Técnico Ejecutivo — Sistema VitaNexo
**Proyecto:** Plataforma Web de Gestión Clínica (Citas Médicas, Historia Clínica, Farmacia, Auditoría y Reportes)  
**Motor de Base de Datos:** Oracle Database 21c XE (`SISTEMACITASMEDICAS`)  
**Backend:** Java 17 + Spring Boot 4.2.0 (`citas-backend`)  
**Frontend:** Vue 3 + Vite + Tailwind CSS (`citas-frontend`)  

---

## 1. Introducción y Alcance
**VitaNexo** es una aplicación web Full-Stack orientada a la gestión clínica integral. Su diseño responde a un principio arquitectónico estricto: **la base de datos concentra las reglas de negocio, el control de concurrencia, la seguridad por filas y la auditoría mediante PL/SQL**, mientras que el backend actúa como una capa puente ligera (API REST) que expone esas operaciones hacia una interfaz moderna en Vue 3.

El sistema atiende cinco roles diferenciados: **Paciente**, **Médico**, **Recepcionista**, **Farmacéutico** y **Administrador**, cada uno con vistas y permisos controlados tanto en la interfaz como en los endpoints REST y en la base de datos.

---

## 2. Stack Tecnológico y Dependencias

### 2.1. Base de Datos
* **Oracle Database 21c Express Edition (XE)** sobre el esquema `SISTEMACITASMEDICAS`.
* **PL/SQL** para paquetes almacenados, procedimientos, funciones, cursores (`SYS_REFCURSOR`), triggers e implementación de **Virtual Private Database (VPD)**.

### 2.2. Backend (`citas-backend/pom.xml`)
* **Lenguaje:** Java 17.
* **Framework:** Spring Boot `4.2.0` (`spring-boot-starter-parent`).
* **Dependencias principales:**
  * `spring-boot-starter-webmvc`: exposición de controladores REST (`@RestController`), serialización JSON y manejo global de excepciones (`@RestControllerAdvice`).
  * `spring-boot-starter-jdbc`: acceso relacional directo con `JdbcTemplate`, `SimpleJdbcCall` y pool de conexiones **HikariCP** (configurado con `maximum-pool-size=10`).
  * `spring-boot-starter-security`: autenticación sin estado (*stateless*) mediante **JWT** (HMAC-SHA256) y cifrado híbrido de contraseñas (`HybridPasswordEncoder` con BCrypt).
  * `com.oracle.database.jdbc:ojdbc11`: driver JDBC oficial de Oracle que permite la comunicación TCP/IP (protocolo Thin) entre Java y Oracle XE.
  * `lombok`: reducción de código repetitivo en DTOs (`@Data`, `@AllArgsConstructor`).

### 2.3. Frontend (`citas-frontend/package.json`)
* **Framework:** Vue `3.5.13` usando Composition API (`<script setup>`).
* **Empaquetador:** Vite `6.0.7`.
* **Estilos e Íconos:** Tailwind CSS `3.4.17` + PostCSS + `lucide-vue-next` `1.0.0` + logotipo SVG personalizado (`BrandLogo.vue`).
* **Comunicación HTTP y Enrutamiento:** `axios` `1.7.9` y `vue-router` `4.5.0`.
* **Visualización de datos:** `chart.js` `4.4.7` para métricas y gráficas en Dashboard y Reportes.

---

## 3. Cómo se Conecta el Backend con la Base de Datos y el Frontend

Esta conexión de tres capas es el núcleo de la arquitectura y responde a cómo Java invoca los objetos PL/SQL de Oracle sin depender de un ORM:

### 3.1. Conexión Backend ↔ Oracle (`ojdbc11` + HikariCP + Spring JDBC)
1. **Driver y Cadena de Conexión (`application.properties`):**
   El backend se conecta utilizando el driver **`oracle.jdbc.OracleDriver`** provisto por la librería **`ojdbc11`** y la URL JDBC Thin:
   `jdbc:oracle:thin:@//localhost:1521/xe`
   Las conexiones físicas no se abren y cierran en cada petición; Spring Boot administra un **pool de conexiones HikariCP** (`maximum-pool-size=10`) que mantiene conexiones reutilizables hacia el esquema `SISTEMACITASMEDICAS`.

2. **Invocación de Paquetes, Procedimientos y Funciones (`SimpleJdbcCall`):**
   Para llamar procedimientos dentro de los paquetes PL/SQL, los repositorios (`*Repository.java`) usan la clase **`SimpleJdbcCall`** de Spring JDBC configurada explícitamente con:
   * `.withSchemaName("SISTEMACITASMEDICAS")`
   * `.withCatalogName("PKG_...")` (nombre del paquete)
   * `.withProcedureName("PRC_...")` (nombre del procedimiento)
   * **`.withoutProcedureColumnMetaDataAccess()`**: decisión clave de rendimiento que evita que Spring consulte las vistas de diccionario de Oracle (`ALL_ARGUMENTS`) en cada llamada, declarando en Java exactamente los `SqlParameter` (entrada `IN`) y `SqlOutParameter` (salida `OUT` o `Types.REF_CURSOR`).

3. **Lectura de Conjuntos de Datos con `SYS_REFCURSOR`:**
   Cuando un procedimiento en Oracle abre un cursor de salida (`p_cursor OUT SYS_REFCURSOR`), el driver `ojdbc11` lo entrega a Java como un `ResultSet`, que `SimpleJdbcCall` transforma directamente en listas de DTOs mediante un `RowMapper`.

4. **Propagación de Identidad para VPD sobre el Pool (`ConnectionCallback` + `DBMS_SESSION`):**
   Como toda la aplicación comparte un único usuario técnico de Oracle (`SISTEMACITASMEDICAS`) en el pool HikariCP, Oracle por sí solo no sabría qué médico está consultando las historias clínicas. Para resolverlo, `HistoriaRepository.findHistorias` toma una conexión del pool y en la **misma conexión**:
   1. Ejecuta `{call DBMS_SESSION.SET_IDENTIFIER(?)}` enviando el nombre de usuario del médico autenticado en el JWT.
   2. Ejecuta la consulta sobre `TBL_HISTORIAS_CLINICAS` (Oracle aplica automáticamente la política VPD `FN_FILTRO_HISTORIAS_MEDICO`).
   3. En un bloque `finally` obligatorio, ejecuta `{call DBMS_SESSION.CLEAR_IDENTIFIER}` antes de devolver la conexión al pool, evitando fugas de contexto entre usuarios.

5. **Traducción de Errores Oracle hacia HTTP (`GlobalExceptionHandler`):**
   Cuando una regla de negocio falla en PL/SQL (por ejemplo `RAISE_APPLICATION_ERROR(-20001, ...)`), Oracle lanza una `SQLException` que Spring envuelve en `UncategorizedSQLException` / `DataAccessException`. `GlobalExceptionHandler` intercepta la excepción, extrae el código numérico (`20001`, `20002`, etc.), limpia la traza técnica (`ORA-XXXXX:` y `ORA-06512`) y devuelve un JSON uniforme `{ "codigoOracle": 20001, "mensaje": "..." }` con el estado HTTP correspondiente (`409 Conflict`, `400 Bad Request`, `403 Forbidden`, `404 Not Found`).

### 3.2. Relación Backend ↔ Frontend (REST + JSON + Axios + JWT)
1. **Autenticación sin estado:** Al iniciar sesión (`POST /api/auth/login`), el backend verifica la contraseña con BCrypt y emite un token **JWT** firmado con HS256 que incluye el rol (`idEntidad`) y el identificador de perfil (`idPerfil`: paciente, médico, farmacéutico, etc.).
2. **Interceptores Axios (`citas-frontend/src/services/api.js`):**
   * *Interceptor de petición:* adjunta automáticamente la cabecera `Authorization: Bearer <token>` en cada llamada hacia `http://localhost:8080/api`.
   * *Interceptor de respuesta:* si recibe un `401 Unauthorized` (token vencido o inválido en endpoints protegidos), limpia la sesión local y redirige a `/login`. Si recibe errores `400`/`403`/`404`/`409` con `codigoOracle`, las vistas los muestran en `AlertBanner.vue` con la referencia `ORA-XXXXX`.
3. **Flujo completo de extremo a extremo:**  
   `Vista Vue` → `Axios (JSON + JWT)` → `JwtAuthenticationFilter` → `Controller (@PreAuthorize)` → `Repository (SimpleJdbcCall / JdbcTemplate)` → `ojdbc11` → `Paquete PL/SQL + Triggers en Oracle` → `JSON de respuesta o error limpio` → `UI`.

---

## 4. Decisiones Arquitectónicas (Por Qué se Implementó Así)

* **Spring JDBC (`SimpleJdbcCall`) en lugar de Spring Data JPA / Hibernate:**  
  Un ORM genera SQL automático y tiende a duplicar validaciones en Java, compitiendo con la lógica almacenada en Oracle. Con Spring JDBC el backend solo transporta parámetros hacia `PKG_*`, respetando la premisa académica de mantener la lógica crítica en base de datos.
* **Validaciones de concurrencia y horarios en PL/SQL (`FOR UPDATE WAIT 3`):**  
  Dos recepcionistas o pacientes podrían intentar reservar el mismo turno al mismo milisegundo. Hacer la validación en Java genera condiciones de carrera. En `PKG_CITAS.prc_reservar_cita` se bloquea pesimistamente la fila del médico (`FOR UPDATE WAIT 3`), asegurando atomicidad real en Oracle.
* **Autenticación híbrida con BCrypt en backend + registro en `PKG_USUARIOS`:**  
  Las contraseñas nunca se almacenan en texto plano; se cifran con BCrypt antes de enviarse a `PKG_USUARIOS.prc_registrar_paciente` o `prc_registrar_staff`.
* **Consolidación de llamadas y paquete `PKG_CONSULTAS`:**  
  Originalmente, algunas lecturas hacían `SELECT` directos desde Java o múltiples viajes a la BD (ej. notificaciones hacía 3 consultas y registrar consulta hacía 3 viajes). Se centralizaron los filtros en `PKG_CONSULTAS` con `SYS_REFCURSOR`, se devolvieron contadores e IDs mediante parámetros `OUT` y se reemplazaron filtros `TRUNC(columna)` por rangos de fecha para permitir uso de índices.
* **Separación operativa para el rol Farmacéutico:**  
  El rol Farmacéutico separa **Dispensación** (entrega y recetas) de **Medicamentos e Inventario** (existencias, alertas activas y reabastecimiento), mientras el Administrador conserva la vista integral.

---

## 5. Resumen de Objetos en Base de Datos (Paquetes, Funciones y Triggers)

### 5.1. Paquetes PL/SQL
| Paquete | Responsabilidad Principal | Procedimientos / Funciones Clave |
| :--- | :--- | :--- |
| **`PKG_USUARIOS`** | Gestión de cuentas, roles, documentos y estados (`201` Activo, `202` Inactivo, `203` Bloqueado). | `prc_registrar_paciente`, `prc_registrar_staff`, `prc_cambiar_estado_usuario` |
| **`PKG_CITAS`** | Agendamiento concurrente, bloques >= 90 min, confirmaciones, cancelaciones y disponibilidad. | `prc_reservar_cita`, `prc_cancelar_cita`, `prc_confirmar_cita`, `prc_marcar_no_asistio`, `prc_cancelacion_masiva`, `prc_crear_bloque_agenda`, `prc_cancelar_bloque_agenda`, `prc_calcular_cupos_bloque`, `prc_obtener_horarios_disponibles` |
| **`PKG_HISTORIA`** | Registro de consultas clínicas (cambiando cita a `503` Atendida), edición y emisión de incapacidades. | `prc_registrar_consulta` (valida médico y devuelve `p_id_historia`), `prc_actualizar_historia`, `prc_emitir_incapacidad` |
| **`PKG_FARMACIA`** | Prescripción de recetas, dispensación parcial/total con descuento atómico de stock y reabastecimiento. | `prc_crear_receta`, `prc_agregar_detalle_receta`, `prc_dispensar_medicamento`, `prc_reabastecer_stock` |
| **`PKG_NOTIFICACIONES`** | Centro de alertas por rol y contadores críticos en una sola llamada. | `fn_contar_stock_critico`, `prc_obtener_notificaciones` |
| **`PKG_REPORTES`** | Indicadores gerenciales de productividad y tasa de cancelación por médico. | `prc_reporte_medicos_cursor`, `prc_resumen_actividad` |
| **`PKG_CONSULTAS`** | Consultas y filtros de lectura mediante `SYS_REFCURSOR` (elimina `SELECT` planos en Java). | `prc_listar_citas`, `prc_listar_agendas`, `prc_listar_medicamentos`, `prc_listar_recetas`, `prc_listar_auditoria` |

### 5.2. Función de Seguridad VPD
* **`FN_FILTRO_HISTORIAS_MEDICO`:** Predicado dinámico asociado a la política VPD de `TBL_HISTORIAS_CLINICAS`. Lee `CLIENT_IDENTIFIER` y restringe las filas al médico titular de la consulta; si el usuario autenticado es Administrador (`ID_ENTIDAD = 104`) o la sesión proviene directamente del propietario `SISTEMACITASMEDICAS` sin identificador externo, devuelve `NULL` permitiendo acceso completo.

### 5.3. Triggers Activos
| Trigger | Tabla / Evento | Función |
| :--- | :--- | :--- |
| **`TRG_VALIDAR_CITA_HISTORIA`** | `BEFORE INSERT` en `TBL_HISTORIAS_CLINICAS` | Impide abrir historia clínica si la cita no está en estado `501` (Programada) o `502` (Confirmada), lanzando `-20012`. |
| **`TRG_AUDIT_HISTORIA`** | `AFTER UPDATE OR DELETE` en `TBL_HISTORIAS_CLINICAS` | Registra en `LOG_AUDITORIA` el valor previo y nuevo del diagnóstico, o el borrado si alguien ejecuta un `DELETE` directo en BD. |
| **`TRG_ALERTA_STOCK`** | `AFTER UPDATE OF stock_disponible` en `TBL_STOCK_FARMACIA` | Cuando `stock_disponible < stock_minimo`, consulta el nombre del medicamento en `TBL_MEDICAMENTOS` y registra una `ALERTA STOCK` en `LOG_AUDITORIA`. |
| **`TRG_AUDIT_CITAS_ESTADO`** | `AFTER UPDATE OF id_estado` en `TBL_CITAS` | Audita automáticamente cada transición de estado (`Programada` → `Confirmada`, `Atendida`, `Cancelada`, `No asistió`). |
| **`TRG_AUDIT_AGENDAS_ESTADO`** | `AFTER UPDATE OF id_estado` en `TBL_AGENDAS_MEDICOS` | Audita cuando un bloque de agenda cambia entre `Disponible`, `Ocupada` o `Cancelada`. |

---

## 6. Optimizaciones y Correcciones Recientes
1. **Reducción de viajes a Oracle (Round-Trips):**
   * `GET /api/notificaciones` pasó de **3 llamadas SQL a 1 sola llamada** a `PKG_NOTIFICACIONES.prc_obtener_notificaciones` usando `P_STOCK_CRITICO` y `P_RECETAS_PENDIENTES` como parámetros `OUT`.
   * `POST /api/historias` pasó de **3 viajes a 1 sola llamada** a `PKG_HISTORIA.prc_registrar_consulta` validando el médico titular en PL/SQL y devolviendo `P_ID_HISTORIA OUT`.
2. **Eliminación de SQL directo en Java para listados/filtros:**
   * Se creó `PKG_CONSULTAS` para que citas, agendas, medicamentos, recetas y auditoría se consulten vía `SYS_REFCURSOR`.
3. **Optimización de filtros de fecha (sargabilidad):**
   * En listados de agendas y horarios disponibles se reemplazó `TRUNC(FECHA_HORA_INICIO) = ...` por rangos `>= TRUNC(p_fecha) AND < TRUNC(p_fecha) + 1`, permitiendo aprovechar índices sobre `FECHA_HORA_INICIO`.
4. **Reglas operativas y experiencia de usuario:**
   * Bloqueo en frontend y PL/SQL de bloques de agenda menores a 90 minutos (`ORA-20008`).
   * Corrección de formato ISO-8601 en horarios disponibles (`YYYY-MM-DD"T"HH24:MI:SS`), evitando errores de parseo en reserva de citas.
   * Alertas de stock ligadas al inventario real actual (`medicamentosCriticos`) y con el nombre exacto del medicamento en `TRG_ALERTA_STOCK`.
