# Guía Completa de Sustentación e Instalación — VitaNexo
**Propósito:** Manual de estudio para el equipo (explicación detallada de cada paquete, trigger, función, flujo Frontend ↔ Backend ↔ Oracle, comparativas sencillas, diccionario técnico y guía paso a paso de instalación desde GitHub).

---

## Parte I — Cómo Funciona el Sistema por Dentro (Flujo Completo y Analogías)

### La Idea Central: "El Restaurante con Cocina Central"
Imagina que el sistema es un restaurante:
* **Frontend (Vue 3)** es la **carta y las mesas**: donde el usuario pide lo que necesita y ve los resultados.
* **Backend (Spring Boot + `ojdbc11`)** es el **mesero**: no cocina los platos ni cambia las recetas; solo toma el pedido (JSON con JWT), valida que el cliente tenga permiso para pedirlo (`@PreAuthorize`), lo lleva a la cocina (Oracle) y trae de vuelta la respuesta o el aviso si algo salió mal.
* **Base de Datos (Oracle PL/SQL)** es la **cocina**: ahí están todas las recetas (`PKG_*`), los guardias de seguridad (`Triggers` y `VPD`) y el inventario real.

Por eso decimos que **el Backend actúa como un puente**: casi toda la inteligencia está guardada dentro de Oracle.

---

## Parte II — Explicación Detallada de Paquetes, Funciones, Métodos y Triggers

### 1. Paquete `PKG_USUARIOS` — Registro, Personal y Control de Acceso
*Archivo SQL:* `6_migracion_roles_auth_documentos.sql` · *Backend:* `AuthController`, `AdminUsuariosController`, `AuthRepository`

1. **`prc_registrar_paciente`:**
   * **Qué hace:** Recibe los datos del formulario de registro (`RegistroView.vue`), verifica que no exista un usuario o documento duplicado, inserta el registro en `TBL_USUARIOS` (con contraseña ya encriptada con BCrypt desde Java) y crea el perfil en `TBL_PACIENTES`. Devuelve `p_id_usuario` y `p_id_paciente` por parámetros `OUT`.
   * **Flujo:** `RegistroView.vue` → `POST /api/auth/register` → `AuthRepository.registrarPaciente` → `PKG_USUARIOS.prc_registrar_paciente`.
2. **`prc_registrar_staff`:**
   * **Qué hace:** Permite al Administrador crear cuentas de **Médico**, **Farmacéutico**, **Recepcionista** o **Administrador** desde `AdminUsuariosView.vue`. Según el rol (`102`, `103`, `104`, `105`), inserta automáticamente en `TBL_USUARIOS` y en la tabla de perfil correspondiente (`TBL_MEDICOS`, `TBL_FARMACEUTICOS`, etc.), registrando el alta en `LOG_AUDITORIA`.
3. **`prc_cambiar_estado_usuario`:**
   * **Qué hace:** Cambia el estado de un usuario entre `201` (Activo), `202` (Inactivo) y `203` (Bloqueado), dejando huella en `LOG_AUDITORIA`. Si queda Inactivo o Bloqueado, `AuthController.login` y `JwtAuthenticationFilter` impiden su ingreso.

---

### 2. Paquete `PKG_CITAS` — Agendas, Reservas y Concurrencia
*Archivo SQL:* `7_correccion_...sql` y `12_ajustes_agendas_y_alertas.sql` · *Backend:* `CitaController`, `AgendaController`, `CitaRepository`, `AgendaRepository`

1. **`prc_crear_bloque_agenda`:**
   * **Qué hace:** Crea un bloque de disponibilidad para un médico en `TBL_AGENDAS_MEDICOS` (ej. `08:00` a `12:30`) y devuelve `p_id_agenda`.
   * **Reglas que valida en Oracle:**
     * La hora de fin debe ser mayor a la de inicio (`-20004`).
     * **Duración mínima de 90 minutos (`-20008`):** Si alguien intenta crear un bloque de `17:00` a `17:01`, PL/SQL lo rechaza con `p_fecha_hora_fin < p_fecha_hora_inicio + INTERVAL '90' MINUTE` (y el frontend `AgendasView.vue` también avisa antes de enviar).
     * **Sin solapamientos (`-20041`):** Verifica que el médico no tenga otro bloque activo cruzado en ese horario.
2. **`prc_obtener_horarios_disponibles`:**
   * **Qué hace:** Toma los bloques disponibles (`401`/`402`) del médico en la fecha elegida, los parte en franjas consecutivas de **90 minutos** usando una consulta recursiva (`WITH franjas ... UNION ALL`), descarta las franjas que ya chocan con citas activas en `TBL_CITAS`, formatea cada fecha en formato ISO (`YYYY-MM-DD"T"HH24:MI:SS`) y las entrega por un **`SYS_REFCURSOR`**.
   * **Comparativa:** Es como mirar la jornada completa de un doctor (ej. 8:00–12:30) y cortar automáticamente "fichas" de hora y media (8:00–9:30, 9:30–11:00, 11:00–12:30), escondiendo las que ya reservó otro paciente.
   * **Flujo:** `AgendarCitaView.vue` (al elegir médico y fecha) → `GET /api/citas/horarios-disponibles` → `CitaRepository.obtenerHorariosDisponibles`.
3. **`prc_reservar_cita`:**
   * **Qué hace:** Inserta una cita en estado `501` (Programada).
   * **Por qué es clave en sustentación (`FOR UPDATE WAIT 3`):**
     Imagina que dos pacientes hacen clic en "Confirmar reserva" para el mismo médico a las 9:30 exactamente al mismo tiempo. El procedimiento hace `SELECT ... FROM tbl_medicos WHERE id_medico = p_id_medico FOR UPDATE WAIT 3`. Eso funciona como **ponerle seguro a la puerta del consultorio durante máximo 3 segundos**: la primera petición entra, verifica que no haya cruce y guarda la cita; la segunda espera a que termine la primera y, al revisar de nuevo, detecta el cruce y lanza `-20001` ("El médico ya tiene una cita programada en esa franja horaria").
4. **`prc_confirmar_cita` / `prc_cancelar_cita` / `prc_marcar_no_asistio`:**
   * Cambian el estado de la cita (`502` Confirmada, `504` Cancelada, `505` No asistió) bloqueando la fila con `FOR UPDATE WAIT 3`. Cuando se cancela o marca *No asistió*, si el bloque de agenda figuraba como `402` (Ocupada), lo libera nuevamente a `401` (Disponible).
   * **Flujo Reagendar:** Desde `GestionCitasView.vue`, cuando Recepcionista o Administrador marcan *No asistió* (o pulsan *Reagendar* en la fila), el enlace envía `idPaciente` y `especialidad` por URL hacia `AgendarCitaView.vue`, que los deja preseleccionados automáticamente.
5. **`prc_cancelacion_masiva`:**
   * **Qué hace:** Para el Administrador cuando un médico no puede atender un día completo. Usa **`BULK COLLECT`** y **`FORALL`** (carga todas las citas y bloques del día en memoria de golpe y los actualiza en lote) para cancelar todas las citas activas (`504`), cancelar los bloques (`403`) y dejar el rastro en `LOG_AUDITORIA`.
6. **`prc_calcular_cupos_bloque`:**
   * Recorre un bloque de agenda en saltos de `90` minutos y devuelve `p_total_cupos` y `p_cupos_disponibles` como parámetros `OUT`.

---

### 3. Paquete `PKG_HISTORIA` + Seguridad VPD (`FN_FILTRO_HISTORIAS_MEDICO`)
*Archivo SQL:* `5_vpd_client_identifier.sql`, `7_correccion_...sql`, `10_optimizacion_...sql` · *Backend:* `HistoriaController`, `HistoriaRepository`

1. **`prc_registrar_consulta`:**
   * **Qué hace:** Recibe `p_id_cita`, `p_id_medico` (opcional), `p_diagnostico` y `p_notas`. En **una sola llamada**:
     1. Verifica que si quien registra es médico, la cita realmente le pertenezca (`-20037`).
     2. Inserta en `TBL_HISTORIAS_CLINICAS` (esto dispara `TRG_VALIDAR_CITA_HISTORIA`).
     3. Cambia la cita a estado `503` (Atendida).
     4. Devuelve `p_id_historia OUT` para que el médico pueda emitir inmediatamente una receta o incapacidad sin hacer otro `SELECT`.
2. **`prc_actualizar_historia` y `prc_emitir_incapacidad`:**
   * Verifican que el médico sea el titular de esa historia (`-20037`), actualizan diagnóstico/notas (disparando `TRG_AUDIT_HISTORIA`) o crean la incapacidad médica validando que `fecha_fin >= fecha_inicio` (`-20040`).
3. **¿Cómo funciona la Seguridad VPD (`FN_FILTRO_HISTORIAS_MEDICO` + `DBMS_SESSION.SET_IDENTIFIER`)?**
   * **El problema:** Todos los usuarios de Spring Boot entran a Oracle usando el mismo usuario de conexión (`SISTEMACITASMEDICAS`). Sin algo adicional, Oracle no distinguiría si quien consulta `TBL_HISTORIAS_CLINICAS` es la Dra. Elena o el Administrador.
   * **La solución (analogía del gafete temporal):** Antes de consultar `TBL_HISTORIAS_CLINICAS`, `HistoriaRepository.findHistorias` toma una conexión del pool HikariCP y le "cuelga el gafete" al usuario con `DBMS_SESSION.SET_IDENTIFIER('demo.medico')`. Oracle intercepta automáticamente el `SELECT`, ejecuta `FN_FILTRO_HISTORIAS_MEDICO` y le pega al `WHERE` la condición de que solo vea historias de sus propias citas (si es Administrador `104`, no filtra nada). Al terminar, en el bloque `finally`, Java quita el gafete con `DBMS_SESSION.CLEAR_IDENTIFIER` antes de devolver la conexión al pool.

---

### 4. Paquete `PKG_FARMACIA` — Prescripción, Dispensación y Stock
*Archivo SQL:* `7_correccion_...sql` · *Backend:* `FarmaciaController`, `FarmaciaRepository`

1. **`prc_crear_receta` y `prc_agregar_detalle_receta`:**
   * Crean la cabecera de la receta en estado `601` (Emitida) y cada medicamento formulado en estado `701` (Pendiente) con su `cantidad_pendiente`.
2. **`prc_dispensar_medicamento`:**
   * Descuenta atómicamente del stock en `TBL_STOCK_FARMACIA` (si no alcanza, lanza error `-20003` de stock insuficiente), resta `cantidad_pendiente` en `TBL_DETALLES_RECETAS` y actualiza automáticamente el estado tanto del detalle (`702` Parcial o `703` Dispensado) como de la receta completa (`602` Dispensada parcial o `603` Dispensada). Al actualizar `stock_disponible`, si baja del mínimo, se dispara automáticamente `TRG_ALERTA_STOCK`.
3. **`prc_reabastecer_stock`:**
   * Suma las nuevas unidades ingresadas al `stock_disponible` en `TBL_STOCK_FARMACIA` y deja registro en `LOG_AUDITORIA` (`REABASTECIMIENTO`).
4. **Módulos en Frontend:**
   * Para **Farmacéutico**, `/farmacia` se muestra como **Dispensación** (solo entrega y recetas) y `/inventario` (`FarmaciaInventarioView.vue`) como **Medicamentos e Inventario** (tabla de stock, reposición y alertas). Para **Administrador**, `/farmacia` conserva la vista unificada.

---

### 5. Paquete `PKG_CONSULTAS` — Lecturas y Filtros con `SYS_REFCURSOR`
*Archivo SQL:* `10_optimizacion_consultas_y_puente.sql` · *Backend:* `CitaRepository`, `AgendaRepository`, `FarmaciaRepository`, `AuditoriaRepository`

* **Por qué existe:** Antes, los listados con filtros se armaban como cadenas `SELECT` dentro de Java. Para que el backend funcione como un puente puro, este paquete agrupa cinco procedimientos de lectura (`prc_listar_citas`, `prc_listar_agendas`, `prc_listar_medicamentos`, `prc_listar_recetas`, `prc_listar_auditoria`) que devuelven cursores `SYS_REFCURSOR`.
* **Optimización clave en `prc_listar_agendas` y `prc_listar_auditoria`:** En lugar de aplicar `TRUNC(columna) = fecha` (que obliga a Oracle a calcular `TRUNC` sobre cada fila e impide usar índices), se filtra por rango `columna >= TRUNC(p_fecha) AND columna < TRUNC(p_fecha) + 1`.

---

### 6. Paquetes `PKG_NOTIFICACIONES` y `PKG_REPORTES`
* **`PKG_NOTIFICACIONES` (`9_...sql` y `10_...sql`):**
  * `fn_contar_stock_critico` cuenta cuántos medicamentos tienen `stock_disponible < stock_minimo`.
  * `prc_obtener_notificaciones` adapta las alertas según el rol (`101` a `105`) y devuelve en **una sola llamada** el cursor de notificaciones + `p_stock_critico` + `p_recetas_pendientes` como parámetros `OUT`.
* **`PKG_REPORTES` (`ReporteRepository.java`):**
  * `prc_reporte_medicos_cursor` calcula totales por estado (`Programadas`, `Confirmadas`, `Atendidas`, `Canceladas`, `No asistió`) y porcentaje de cancelación por cada médico en un rango de fechas, devolviendo un `SYS_REFCURSOR` para las gráficas de `ReportesView.vue` y `DashboardView.vue`.

---

### 7. Triggers Activos en Oracle (Los "Vigilantes Automáticos")
Un trigger es una regla que **se dispara sola** cuando ocurre un `INSERT`, `UPDATE` o `DELETE`, sin importar desde dónde se haga el cambio (desde la web o directo en SQL).

1. **`TRG_VALIDAR_CITA_HISTORIA` (`BEFORE INSERT` en `TBL_HISTORIAS_CLINICAS`):**
   * *Analogía:* El portero que revisa el tiquete antes de dejarte entrar a consulta. Si la cita está Cancelada (`504`) o Ya Atendida (`503`), bloquea la inserción con `ORA-20012`.
2. **`TRG_AUDIT_HISTORIA` (`AFTER UPDATE OR DELETE` en `TBL_HISTORIAS_CLINICAS`):**
   * *Analogía:* La cámara de seguridad de un archivo médico. Si alguien modifica un diagnóstico o intenta borrar una historia (`DELETE`), guarda automáticamente en `LOG_AUDITORIA` quién lo hizo, qué había antes y qué quedó después.
3. **`TRG_ALERTA_STOCK` (`AFTER UPDATE OF stock_disponible` en `TBL_STOCK_FARMACIA`):**
   * *Analogía:* El sensor del estante de bodega. Cuando al dispensar baja `stock_disponible` por debajo de `stock_minimo`, busca el nombre real del medicamento en `TBL_MEDICAMENTOS` y registra una fila `ALERTA STOCK` en `LOG_AUDITORIA`. (Y en el frontend, la alerta roja urgente se muestra únicamente mientras existan medicamentos bajo mínimo, desapareciendo apenas se reabastece).
4. **`TRG_AUDIT_CITAS_ESTADO` (`AFTER UPDATE OF id_estado` en `TBL_CITAS`):**
   * Registra automáticamente cada cambio de estado de una cita (ej. de `501` Programada a `502` Confirmada o `505` No asistió) en `LOG_AUDITORIA`.
5. **`TRG_AUDIT_AGENDAS_ESTADO` (`AFTER UPDATE OF id_estado` en `TBL_AGENDAS_MEDICOS`):**
   * Registra automáticamente cambios de estado en bloques de agenda (`Disponible`, `Ocupada`, `Cancelada`) en `LOG_AUDITORIA`.

---

## Parte III — Diccionario de Términos Técnicos

| Término | Significado Sencillo |
| :--- | :--- |
| **Paquete (Package)** | Carpeta lógica dentro de Oracle que agrupa procedimientos y funciones de un mismo tema (ej. `PKG_CITAS`). Tiene **Especificación** (la portada con los nombres y parámetros) y **Cuerpo / Body** (el código interno). |
| **Procedimiento (`PROCEDURE`)** | Rutina en PL/SQL que ejecuta una tarea (insertar, validar, actualizar) y puede recibir parámetros `IN` y devolver resultados por parámetros `OUT`. |
| **Función (`FUNCTION`)** | Rutina en PL/SQL que siempre retorna un único valor (`RETURN`), por ejemplo un conteo (`NUMBER`) o una condición de texto (`VARCHAR2` en VPD). |
| **Trigger (Disparador)** | Bloque PL/SQL automático que Oracle ejecuta antes (`BEFORE`) o después (`AFTER`) de un `INSERT`, `UPDATE` o `DELETE` sobre una tabla. |
| **`SYS_REFCURSOR`** | Puntero o "ventana" hacia el resultado de un `SELECT` que un procedimiento de Oracle entrega al backend Java para leer varias filas. |
| **Parámetro `IN` / `OUT`** | `IN` es un dato que Java le envía a Oracle; `OUT` es un dato (como un ID generado o un conteo) que Oracle le devuelve a Java sin tener que hacer otro `SELECT`. |
| **Bloqueo Pesimista (`FOR UPDATE WAIT 3`)** | Instrucción SQL que bloquea temporalmente una fila mientras una transacción la usa (esperando máximo 3 segundos si otro usuario la tiene ocupada) para evitar citas duplicadas a la misma hora. |
| **VPD (Virtual Private Database)** | Seguridad de Oracle a nivel de fila: agrega automáticamente una condición `WHERE` oculta a las consultas de una tabla según quién esté conectado. |
| **`CLIENT_IDENTIFIER`** | Etiqueta de sesión en Oracle que Java establece con `DBMS_SESSION.SET_IDENTIFIER` para decirle a la VPD qué usuario real de la aplicación está haciendo la consulta. |
| **Driver JDBC (`ojdbc11`)** | Librería oficial de Oracle que traduce las llamadas Java al protocolo de red que entiende Oracle Database. |
| **Pool de Conexiones (HikariCP)** | Conjunto de conexiones ya abiertas hacia Oracle (en este proyecto máximo 10) que Java reutiliza entre peticiones para no perder tiempo conectándose cada vez. |
| **`SimpleJdbcCall`** | Clase de Spring JDBC usada para invocar procedimientos de paquetes Oracle declarando sus parámetros `IN` y `OUT`. |
| **`.withoutProcedureColumnMetaDataAccess()`** | Opción de `SimpleJdbcCall` que le indica a Spring que confíe en los parámetros declarados en Java y no haga consultas extra al diccionario de Oracle en cada llamada. |
| **`RAISE_APPLICATION_ERROR`** | Instrucción PL/SQL que detiene una operación y envía un código de error personalizado (`-20001` a `-20044`) y un mensaje claro hacia Java. |
| **Sargabilidad (Rango vs `TRUNC`)** | Escribir `fecha >= inicio AND fecha < fin` en lugar de `TRUNC(fecha) = ...` para que Oracle pueda usar el índice de la columna y responder más rápido. |
| **JWT (JSON Web Token)** | Credencial firmada que recibe el frontend al iniciar sesión y reenvía en cada petición HTTP para demostrar su identidad y rol sin guardar sesiones en memoria del servidor. |

---

## Parte IV — Guía Paso a Paso de Instalación desde GitHub (Para el Equipo)

### Requisitos Previos en cada Computador
1. **Git** instalado.
2. **Oracle Database 21c Express Edition (XE)** instalado y en ejecución en el puerto `1521` (servicio `xe`), junto con **SQL*Plus** o **SQL Developer**.
3. **Java JDK 17** (o superior, compatible con Spring Boot).
4. **Node.js 18 LTS o 20 LTS** (incluye `npm`).

---

### Paso 1 — Clonar los 3 Repositorios desde GitHub
Abre una terminal (PowerShell o Git Bash) en una carpeta raíz (ej. `sistemacitasmedicas`) y clona los tres repositorios oficiales:
```powershell
mkdir sistemacitasmedicas
cd sistemacitasmedicas
git clone https://github.com/samy050819-maker/SISTEMACITAS-ODB.git database
git clone https://github.com/samy050819-maker/SISTEMACITAS-BACKEND.git citas-backend
git clone https://github.com/samy050819-maker/SISTEMACITAS-FRONTEND.git citas-frontend
```

---

### Paso 2 — Configurar e Instalar la Base de Datos en Oracle 21c XE
1. Entra a la carpeta `database`:
   ```powershell
   cd database
   ```
2. Si es la primera vez que creas el usuario en Oracle en ese computador, conéctate como `SYSTEM` o `SYS AS SYSDBA` en SQL*Plus y crea el usuario `SISTEMACITASMEDICAS`:
   ```sql
   ALTER SESSION SET "_ORACLE_SCRIPT"=true;
   CREATE USER SISTEMACITASMEDICAS IDENTIFIED BY SISTEMACITASMEDICAS2026;
   GRANT CONNECT, RESOURCE, DBA TO SISTEMACITASMEDICAS;
   ALTER USER SISTEMACITASMEDICAS QUOTA UNLIMITED ON USERS;
   EXIT;
   ```
3. *(Opcional si quieres cargar además los datos de ejemplo del dump)* importa `sistemacitasmedicas.dmp`:
   ```powershell
   imp SISTEMACITASMEDICAS/SISTEMACITASMEDICAS2026@localhost:1521/xe file=sistemacitasmedicas.dmp full=y ignore=y
   ```
4. Ejecuta el instalador maestro (con soporte UTF-8 para tildes) para crear/actualizar tablas, paquetes, triggers, VPD y optimizaciones:
   ```powershell
   $env:NLS_LANG="AMERICAN_AMERICA.AL32UTF8"
   sqlplus SISTEMACITASMEDICAS/SISTEMACITASMEDICAS2026@localhost:1521/xe @00_instalar_todo.sql
   ```
   Al final verás la lista de objetos (`PACKAGE`, `PACKAGE BODY`, `TRIGGER`, `FUNCTION`) todos en estado **`VALID`**.
5. *(Opcional, si deseas empezar completamente sin datos de prueba anteriores)*:
   ```powershell
   sqlplus SISTEMACITASMEDICAS/SISTEMACITASMEDICAS2026@localhost:1521/xe @11_limpiar_datos_prueba.sql
   ```

---

### Paso 3 — Configurar y Levantar el Backend (`citas-backend`)
1. Crea (si no existe, ya que está ignorado en `.gitignore`) el archivo `citas-backend\src\main\resources\application.properties` con:
   ```properties
   server.port=8080
   spring.datasource.url=jdbc:oracle:thin:@//localhost:1521/xe
   spring.datasource.username=SISTEMACITASMEDICAS
   spring.datasource.password=SISTEMACITASMEDICAS2026
   spring.datasource.driver-class-name=oracle.jdbc.OracleDriver
   spring.datasource.hikari.maximum-pool-size=10
   app.jwt.secret=${JWT_SECRET:MediCitasOracle2026ClaveSecretaSuperSeguraParaFirmarTokensHS256!}
   app.jwt.expiration-ms=${JWT_EXPIRATION_MS:86400000}
   app.demo-users.enabled=${DEMO_USERS_ENABLED:true}
   ```
2. Desde la carpeta `citas-backend`, ejecuta:
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
3. Espera a ver el mensaje `Started CitasBackendApplication` en el puerto `8080`. Al arrancar por primera vez, `DemoUsersInitializer` creará automáticamente las 5 cuentas demo si no existían.

---

### Paso 4 — Instalar Dependencias y Levantar el Frontend (`citas-frontend`)
1. Abre **otra terminal** y ve a la carpeta `citas-frontend`:
   ```powershell
   cd citas-frontend
   npm install
   npm run dev
   ```
2. Abre el navegador en **`http://localhost:5173`**.

---

### Paso 5 — Probar con las Cuentas Demo
En la pantalla de login de desarrollo verás los 5 botones rápidos (contraseña para todos: **`Demo2026*`**):
* **Administrador:** `demo.admin`
* **Médico:** `demo.medico`
* **Recepcionista:** `demo.recepcion`
* **Farmacéutico:** `demo.farmacia`
* **Paciente:** `demo.paciente`

### Solución Rápida de Problemas Comunes
* **Error de tildes o caracteres raros en mensajes Oracle:** Asegúrate de definir `NLS_LANG=AMERICAN_AMERICA.AL32UTF8` antes de correr `sqlplus`.
* **El backend no conecta a Oracle (`ORA-12541` / `Listener refused`):** Verifica que el servicio de Windows `OracleServiceXE` y `OracleOraDB21Home1TNSListener` estén iniciados.
* **El puerto `8080` o `5173` está ocupado:** Cierra instancias previas o verifica qué proceso usa el puerto con `netstat -ano | findstr :8080`.
