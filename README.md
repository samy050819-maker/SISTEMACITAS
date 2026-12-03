# VitaNexo — Sistema de Gestión Clínica (Oracle PL/SQL + Spring Boot + Vue 3)

Plataforma web Full-Stack para la gestión integral de citas médicas, agendas, historias clínicas con seguridad VPD, dispensación e inventario farmacéutico, auditoría automática y reportes gerenciales.

## Arquitectura General
* **Base de Datos (`citas-backend/database/`):** Oracle 21c XE (`SISTEMACITASMEDICAS`). Concentra toda la lógica de negocio, validaciones de concurrencia, auditoría y seguridad en paquetes PL/SQL, triggers y política VPD.
* **Backend (`citas-backend/`):** Java 17 + Spring Boot 4 (`Spring Web`, `Spring JDBC`, `Spring Security`, `ojdbc11`). Actúa como puente REST ligero invocando procedimientos y cursores de Oracle. Puerto `8080`.
* **Frontend (`citas-frontend/`):** Vue 3 (`<script setup>`) + Vite + Tailwind CSS + Axios + Chart.js. Puerto `5173`.

## Inicio Rápido
1. **Base de datos:** Importar `citas-backend/database/sistemacitasmedicas.dmp` en Oracle 21c XE y ejecutar `@00_instalar_todo.sql` conectado como `SISTEMACITASMEDICAS`.
2. **Backend:** Desde `citas-backend/`, ejecutar `.\mvnw.cmd spring-boot:run`.
3. **Frontend:** Desde `citas-frontend/`, ejecutar `npm install` y `npm run dev`.

## Documentación
* [Documento Técnico Ejecutivo](docs/01_DOCUMENTO_TECNICO_EJECUTIVO.md)
* [Guía Detallada de Sustentación e Instalación](docs/02_GUIA_SUSTENTACION_E_INSTALACION.md)
* [README Backend](citas-backend/README.md) · [README Frontend](citas-frontend/README.md)
