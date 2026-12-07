# VitaNexo Backend (`citas-backend`)

API REST en **Java 17 + Spring Boot** diseñada como puente directo hacia **Oracle 21c XE** mediante **Spring JDBC (`SimpleJdbcCall` y `JdbcTemplate`)** y el driver **`ojdbc11`** (sin JPA/Hibernate).

## Stack y Dependencias
* `spring-boot-starter-webmvc` (Controladores REST + manejo global de excepciones)
* `spring-boot-starter-jdbc` (HikariCP + `JdbcTemplate` + `SimpleJdbcCall`)
* `spring-boot-starter-security` (JWT HS256 sin estado + BCrypt híbrido)
* `com.oracle.database.jdbc:ojdbc11` (Driver JDBC oficial de Oracle)
* `lombok`

## Objetos Oracle Utilizados (`database/`)
* **Paquetes PL/SQL:** `PKG_USUARIOS`, `PKG_CITAS`, `PKG_HISTORIA`, `PKG_FARMACIA`, `PKG_NOTIFICACIONES`, `PKG_REPORTES`, `PKG_CONSULTAS`.
* **Triggers:** `TRG_ALERTA_STOCK`, `TRG_AUDIT_HISTORIA`, `TRG_VALIDAR_CITA_HISTORIA`, `TRG_AUDIT_CITAS_ESTADO`, `TRG_AUDIT_AGENDAS_ESTADO`.
* **Seguridad VPD:** Función `FN_FILTRO_HISTORIAS_MEDICO` mediante `DBMS_SESSION.SET_IDENTIFIER`.

## Configuración y Arranque Local
1. Clonar e instalar el repositorio de base de datos (`SISTEMACITAS-ODB`) en Oracle 21c XE (`localhost:1521/xe`) ejecutando `@00_instalar_todo.sql`.
2. Configurar `src/main/resources/application.properties` (ignorado en `.gitignore`) con conexión a `jdbc:oracle:thin:@//localhost:1521/xe`, usuario `SISTEMACITASMEDICAS` y `app.demo-users.enabled=true`.
3. Levantar el servidor en `http://localhost:8080`:
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
4. Variables de entorno opcionales: `JWT_SECRET`, `JWT_EXPIRATION_MS`, `DEMO_USERS_ENABLED`.
