# NAVI-3 · IM-01 · I1 — Evidencia de implementación

Fecha de ejecución local 2026-12-14. **Entrega parcial.** Hay configuración y código de arranque en el directorio de trabajo. Se verificó el modelo de Compose y varios controles estáticos. El entorno ejecutable integrado sigue bloqueado.

## 1. Resumen

- **Implementado.** Un backend Spring Boot con punto de entrada en `ec.navispace`, Actuator, Maven Wrapper, configuración JDBC y ejecución temporal de Flyway. La migración inicial comprueba las versiones y una operación PostGIS sobre un punto sintético.
- **Implementado.** Pantalla inicial de Navi Space, enrutamiento, TypeScript estricto, estilos, pruebas y Dockerfiles multietapa. El frontend está preparado para integrar Fetch cuando existan operaciones autorizadas.
- **Implementado.** Compose con aprovisionamiento de roles, credenciales por archivo, redes separadas y arranque ordenado `db → migrate → backend → edge`. Actuator tiene un puerto de gestión separado en Compose.
- **Verificado.** Configuración base y overlay por Compose, posición de servicios en el modelo, puertos publicados, dependencias de arranque, sintaxis básica y generación de secretos sin sobrescritura.

## 2. Archivos creados y modificados

El directorio no contenía archivos de proyecto. Todos los archivos son nuevos.

| Área | Archivos |
| --- | --- |
| Raíz | `README.md`, `CONTRIBUTING.md`, `AGENTS.md`, `.gitignore`, `.gitattributes`, `.editorconfig`, `.dockerignore`, `.env.example` |
| Backend | `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`, `README.md`, `Dockerfile`, `.dockerignore`, clase de arranque y clase de Flyway, archivos YAML, migración V1 y pruebas `ArchitectureTest`, `LivenessTest` y `PostgisTest` |
| Frontend | `package.json`, `.npmrc`, `README.md`, `Dockerfile`, `index.html`, `vite.config.ts`, `tsconfig.json`, archivos en `src/` y `tests/App.test.tsx` |
| Despliegue | `compose.yaml`, `compose.dev.yaml`, `caddy/Caddyfile`, `database/provisioning/20-navispace.sh`, `database/verify.sql`, `scripts/init-secrets.mjs`, `README.md` |
| Documentación y CI | `docs/api/README.md`, este informe, `cartography/README.md` y `.github/workflows/ci.yaml` |

Los únicos archivos generados con credenciales quedaron bajo `.secrets/`. Git excluye también `.env` y la caché de diagnóstico `.local/`.

## 3. Estructura resultante

```text
.github/workflows/
backend/
  .mvn/wrapper/
  src/main/java/ec/navispace/bootstrap/
  src/main/resources/db/migration/
  src/test/java/ec/navispace/
  src/test/resources/
frontend/
  src/app/
  src/features/start/
  src/styles/
  tests/
cartography/
deployment/
  caddy/
  database/provisioning/
  scripts/
docs/
  api/
  evidence/
```

Las capas V1 quedan definidas en `AGENTS.md` y ArchUnit. El cuerpo propio de este incremento se concentra en arranque y ensamblaje. Las capas de negocio y directorios auxiliares se poblarán cuando tengan contenido.

## 4. Auditoría de versiones

| Componente | Objetivo | Resultado efectivo |
| --- | --- | --- |
| Windows, CPU y Git | Inspección local | Windows 11, compilación 26100, x64, Git 2.56.0.windows.2 |
| Eclipse Temurin | 25.0.5.1+2 | Publicación oficial e imágenes JDK y JRE confirmadas. Instalado local 21.0.13.1+2. [Adoptium](https://github.com/adoptium/temurin25-binaries/releases/tag/jdk-25.0.5.1%2B2) · [Imágenes](https://github.com/docker-library/official-images/blob/master/library/eclipse-temurin) |
| Maven Wrapper y Maven | 3.3.4 y 3.10.3 | Scripts Apache 3.3.4 disponibles en caché. Distribución 3.10.3 publicada; bloqueada su descarga. Maven 3.9.16 se ejecutó solo para diagnóstico offline. [Wrapper](https://github.com/apache/maven-wrapper/releases/tag/maven-wrapper-3.3.4) · [Maven 3.10.3](https://maven.apache.org/docs/3.10.3/release-notes.html) |
| Spring Boot | 4.1.3 | Release, BOM y nombres de los starters confirmados en documentación oficial. POM de Maven Central bloqueado en terminal y ausente de la caché local. Boot requiere Java 17 a 27 y Maven 3.6.3 o superior. El proyecto compila para Java 25. [Requisitos](https://docs.spring.io/spring-boot/4.1/system-requirements.html) · [Coordenadas](https://docs.spring.io/spring-boot/4.1/appendix/dependency-versions/coordinates.html) |
| ArchUnit | 1.5.1 | Release pública. Soporte de bytecode Java 25 respaldado por la línea 1.5; resolución y prueba local bloqueadas. [ArchUnit](https://github.com/TNG/ArchUnit/releases/tag/v1.5.1) · [Compatibilidad](https://github.com/TNG/ArchUnit/releases) |
| Node.js y npm | 24.24.0 y 11.21.3 | Release e imagen de Node confirmadas, npm incluido confirmado por el manifiesto de Node. Local 24.22.0 y npm 11.19.1. [Node](https://nodejs.org/en/blog/release/v24.24.0) · [npm incluido](https://github.com/nodejs/node/blob/v24.24.0/deps/npm/package.json) · [Imagen Node](https://github.com/docker-library/official-images/blob/master/library/node) |
| React y React DOM | 19.3.0 | Release y manifiesto confirmados. El peer de React DOM es React `^19.3.0`. Descarga y resolución local bloqueadas. [React](https://github.com/react/react/releases/tag/v19.3.0) · [React DOM](https://github.com/react/react/blob/v19.3.0/packages/react-dom/package.json) |
| TypeScript | 6.0.2 | Release oficial. Sin resolución local. [TypeScript](https://github.com/microsoft/TypeScript/releases/tag/v6.0.2) |
| Vite | 8.4.2 | Manifiesto oficial. Node `^20.19.0\|\| >=22.12.0` admite el objetivo. Sin resolución local. [Vite](https://github.com/vitejs/vite/blob/v8.4.2/packages/vite/package.json) |
| React Router | 7.18.7 | Release y manifiesto confirman Node `>=20` y peers React, React DOM y tipos React `>=18`. Sin resolución local. [React Router](https://github.com/remix-run/react-router/blob/react-router%407.18.7/packages/react-router/package.json) |
| MapLibre GL JS | 6.22.0 | Versión publicada en npm, Node `>=16.14.0` y npm `>=8.1.0` en manifiesto. Sin resolución local. [npm](https://www.npmjs.com/package/maplibre-gl?activeTab=versions) · [Manifiesto](https://github.com/maplibre/maplibre-gl-js/blob/v6.22.0/package.json) |
| Vitest | 5.1.2 | Release pública y tarball enumerado en la caché. Admite Node 24 y Vite 8 en su manifiesto. Sin instalación ni ejecución. [Vitest](https://github.com/vitest-dev/vitest/blob/v5.1.2/packages/vitest/package.json) |
| PostgreSQL y PostGIS | 18.7 y 3.7.0 | El registro publica ambos paquetes en la imagen candidata para `linux/amd64`. Falta la verificación SQL en ejecución. [Imagen y capas](https://hub.docker.com/layers/postgis/postgis/18-3.7/images/sha256-f436a4af5c16c778c33f3f50e2ad8bbd34c1399503f749d54bbd16d221b3599c) |
| Docker y Compose | Verificar | CLI Docker 29.9.3 instalado fuera de PATH. Compose 5.7.1 operó al invocar el plugin directamente. Motor inaccesible. |
| Caddy | 2.11.9 Alpine | Tag oficial fijado, pendiente descarga y arranque. [Docker Hub](https://hub.docker.com/_/caddy/) |
| QGIS | 3.44.16 LTR | Distribución publicada. Herramienta externa, sin instalación en esta entrega. [QGIS](https://www.qgis.org/downloads-list/) |
| OpenAPI | 3.1.2, revisión 0.1.1 | Especificación disponible. El anexo normativo de Navi Space está ausente. [OpenAPI Initiative](https://spec.openapis.org/oas/v3.1.2.html) |

Los metadatos de los proyectos respaldan la compatibilidad declarada del frontend. La resolución efectiva de todo el árbol, incluidos los peers y los paquetes por plataforma, sigue bloqueada. Se fijaron adicionalmente `@types/node@24.10.1`, `@types/react@19.3.0` y `@types/react-dom@19.3.0`.

## 5. Dependencias transitivas

Versiones publicadas en el [BOM de Spring Boot 4.1.3](https://docs.spring.io/spring-boot/4.1/appendix/dependency-versions/coordinates.html). El árbol efectivo permanece pendiente de `dependency:tree`.

| Componente | BOM publicado |
| --- | --- |
| Spring Framework | 7.0.11 |
| Spring Security | 7.1.3, uso previsto para IM-02 |
| Tomcat embebido | 11.0.27 |
| Jackson | 3.1.8 para `tools.jackson.core:jackson-databind`; 2.21.8 para la coordenada `com.fasterxml` |
| PostgreSQL JDBC, HikariCP y Flyway | 42.7.14, 7.0.2 y 12.4.0 |
| JUnit Jupiter y Mockito | 6.0.3 y 5.23.0 |
| Micrometer y Logback | 1.17.3 y 1.5.38 |
| Hibernate Validator | 9.1.6.Final, implementación de Bean Validation usada por el starter |

Flyway documenta compatibilidad con PostgreSQL 18. [Redgate](https://documentation.red-gate.com/flyway/reference/database-driver-reference/postgresql-database)

## 6. Comandos ejecutados

- Inventario y Git. `Get-ChildItem -Force`, `rg --files --hidden`, `git rev-parse`, `git status`, `git init -b main`, `git ls-files --others --exclude-standard`, `git check-ignore`, `git add --dry-run --all`.
- Toolchain y conectividad. `git --version`, `java -version`, `node --version`, `npm.cmd --version`, `docker --version`, `docker info`, `docker-compose.exe version`, `wsl.exe --list --verbose`, `curl.exe` contra distribuciones, Maven Central, npm y Docker Hub, `npm.cmd cache ls` y `npm.cmd view … --offline`.
- Backend. `mvnw.cmd --version`, `mvnw.cmd --batch-mode --no-transfer-progress verify`, `mvnw.cmd --batch-mode --no-transfer-progress dependency:tree` y `mvn --offline … -f backend/pom.xml validate` usando el Maven 3.9.16 de la caché como diagnóstico.
- Frontend. `npm.cmd install --package-lock-only` con y sin modo offline, `npm.cmd ci --offline`, `npm.cmd run typecheck`, `npm.cmd run test`, `npm.cmd run build`, `npm.cmd run dev`.
- Despliegue. `docker-compose.exe … config --quiet` y `config --format json` para base y overlay, `up -d db`, `build edge`, `run --rm migrate`, intento de arranque de Docker Desktop, `node deployment/scripts/init-secrets.mjs` dos veces, `node --check` y `bash -n`. Se revisaron XML, JSON y firmas típicas de secretos sobre los candidatos a Git.

## 7. Pruebas y comprobaciones

| Comprobación | Estado | Evidencia |
| --- | --- | --- |
| Compose base y dev | **Verificado** | Código 0 en ambas configuraciones; aserciones sobre redes, puertos, volumen y condiciones de dependencia. |
| Scripts y manifiestos | **Verificado** | Bash y Node aceptaron la sintaxis de los scripts; PowerShell leyó XML/JSON. El generador creó los archivos locales y los conservó en una segunda invocación. Se revisaron 47 archivos candidatos sin coincidencias de firmas de secretos. Los enlaces locales resolvieron y Git confirmó que el futuro OpenAPI queda fuera de la normalización de texto. |
| Maven Wrapper, build y árbol efectivo | **Bloqueado** | Salida 1 al descargar Maven. Maven 3.9.16 offline tampoco resolvió el padre 4.1.3. Ninguna prueba Java llegó a ejecutarse. |
| Resolución npm y `npm ci` | **Bloqueado** | `ENOTCACHED` offline y `EACCES` online. `npm ci` devolvió `EUSAGE` por la ausencia del lockfile. |
| TypeScript, Vitest, build Vite y servidor dev | **Bloqueado** | Los scripts devolvieron 1 por binarios de dependencias ausentes. Vitest y Vite quedaron sin ejecutar. |
| PostgreSQL, Flyway y edge | **Bloqueado** | `up db`, `run migrate` y `build edge` no conectaron con el motor Docker. No se ejecutaron las consultas SQL ni las migraciones. |
| Spring Boot y sondas HTTP | **Pendiente** | Las comprobaciones HTTP dependen de compilar o construir la imagen. Se prepararon pruebas de liveness con base inaccesible y de readiness con una base real. |
| Revisión arquitectónica | **Verificado parcialmente** | Revisión estática de paquetes, imports y dependencias declaradas. ArchUnit no llegó a ejecutar ninguna regla; las capas sin clases no tienen cobertura de dependencias. |
| GitHub Actions | **Pendiente** | Workflow en el directorio local. Su ejecución remota se comprobará durante la integración. |

## 8. Salud y conectividad

- HTTPS desde la terminal devolvió `000` y errores de conexión a Maven Central, npm, Adoptium, Node.js, distribuciones PostgreSQL/PostGIS/QGIS y Docker Hub. Las publicaciones y metadatos se consultaron por el acceso de investigación web.
- Docker CLI no alcanzó `npipe:////./pipe/docker_engine`. WSL devolvió `E_ACCESSDENIED`. Lanzar Docker Desktop no habilitó el motor en este entorno.
- Docker Hub reporta el digest `sha256:f436a4af5c16c778c33f3f50e2ad8bbd34c1399503f749d54bbd16d221b3599c`, `PGDATA=/var/lib/postgresql/18/docker` y `VOLUME /var/lib/postgresql`. La inspección desde Docker, `SELECT version()`, `SELECT PostGIS_Full_Version()` y las respuestas Actuator siguen pendientes. [Capas de la imagen](https://hub.docker.com/layers/postgis/postgis/18-3.7/images/sha256-f436a4af5c16c778c33f3f50e2ad8bbd34c1399503f749d54bbd16d221b3599c)

## 9. Problemas y alternativas

- La salida de terminal a registros está bloqueada. La alternativa compatible para conservar el stack es resolver los artefactos exactos en un entorno autorizado con acceso a los registros y a Docker Linux, o precargar los binarios y artefactos exactos verificados.
- Maven 3.9.16 satisface el requisito de Maven publicado por Spring Boot 4.1.3 y sirve para diagnóstico sujeto a disponer de las dependencias. Node 24.22.0 satisface los rangos publicados de los paquetes consultados y permitió ejecutar el generador de secretos. El cierre requiere la pareja fijada Node/npm y el Wrapper 3.10.3. Java 21 local cumple el mínimo de Boot y requiere JDK 25 para compilar el objetivo del proyecto.
- PowerShell bloquea `npm.ps1`; se usó `npm.cmd`. El plugin de Compose se ejecutó por ruta absoluta. El permiso de escritura de `.git` bloqueó la creación de `index.lock`.

## 10. Desviaciones

Faltan `frontend/package-lock.json` y el OpenAPI normativo. Quedan sin completar el build reproducible, la comprobación integrada y el commit. El manifiesto del frontend, el POM y las imágenes conservan las versiones objetivo. La redacción oficial de RR-01 a RR-10 queda referenciada en `AGENTS.md` y pendiente de incorporación desde la fuente DDD.

## 11. HA-01, HA-09 y G0

| Control | Estado |
| --- | --- |
| HA-01 | **Pendiente de cierre.** Hay implementación y verificaciones estáticas. Faltan evidencia de ejecución y comprobación formal contra el criterio normativo. |
| HA-09 | **Pendiente de cierre.** Falta el anexo original y su validación. El equipo debe contrastar la evidencia con el criterio normativo. |
| G0 | **Abierto.** Faltan ratificación grupal, verificaciones de ejecución y evidencias obligatorias. |

## 12. Git

Rama local `main` inicializada. `HEAD` aún carece de commit y los archivos están sin agregar al índice. El intento de preparación produjo `Unable to create '.git/index.lock': Permission denied`. Mensaje previsto `chore(NAVI-3): initialize Navi Space V1 monolithic foundation`, con identificación de avance parcial si el commit se prepara antes de resolver los bloqueos. Las operaciones remotas quedan a cargo de OpenCode.

## 13. Pendientes para OpenCode

1. Exportar el anexo OpenAPI original de la sección 26 de Confluence a `docs/api/openapi.yaml`. Comprobar el SHA-256 `ff82c8aeccdf9dc79ad5157007256546ee2bf25c8498afe509702fc4aee371db`, OpenAPI 3.1.2, revisión 0.1.1, 35 rutas, 54 operaciones, 88 esquemas y prefijo `/api/v1`.
2. Resolver las versiones exactas, verificar peers y generar el lockfile con npm 11.21.3. Ejecutar Maven Wrapper, ArchUnit, TypeScript, Vitest y construir ambas imágenes. Registrar el árbol Maven y las versiones realmente instaladas.
3. Ejecutar el stack local con Docker operativo. Verificar el digest, las versiones internas, Flyway, roles, las tres sondas directas, HTTP 404 de Actuator vía Caddy y la carga de la pantalla inicial.
4. Incorporar la redacción aprobada de RR-01 a RR-10 y contrastar los criterios oficiales de HA-01, HA-09 y G0 antes de solicitar la ratificación del grupo.
5. Agregar y revisar los archivos con permiso de escritura sobre Git, registrar el bit ejecutable de `backend/mvnw` y crear el commit de NAVI-3. Comprobar la ejecución de GitHub Actions después de publicar.

---

# Verificación de integración · OpenCode · 2026-12-14

Las secciones 1 a 13 conservan la entrega de Codex sin alteraciones. Esta segunda parte registra únicamente comprobaciones ejecutadas durante la integración. Distingue **verificado ahora**, **pendiente** y **bloqueado**.

## 14. Entorno efectivo

| Componente | Valor observado |
| --- | --- |
| Maven Wrapper | 3.10.3 (`C:\Users\Cinthya\.m2\wrapper\dists\...`), ejecutado correctamente |
| JDK de compilación | Eclipse Temurin 25.0.5.1+2, provisionado en `.local/toolchain/jdk-25` (ignorado por Git) |
| JDK del sistema | Temurin 21.0.13.1 (insuficiente: el POM fija `release 25`) |
| Node.js y npm | 24.24.0 y 11.21.3, provisionados en `.local/toolchain/node-24.24.0` |
| Docker CLI / Compose | 29.9.3 / 5.7.1 en `C:\Program Files\Docker\Docker\resources` |
| Red | Maven Central, registry.npmjs.org y github.com respondieron 200 |

Las dos distribuciones exactas se instalaron dentro del proyecto para no modificar el sistema. El JDK y Node globales siguen en 21.0.13.1 y 24.22.0; el POM y `package.json` no se modificaron.

## 15. Backend verificado

- `mvnw.cmd --batch-mode --no-transfer-progress verify` → **BUILD SUCCESS** con JDK 25.
- Pruebas: 10 ejecutadas, 0 fallos, 1 omitida (`PostgisTest`, requiere base real).
- `ArchitectureTest`: 8 reglas ArchUnit en verde.
- `LivenessTest`: liveness 200, readiness 503 y salud global 503 con base inaccesible.
- Artefacto: `backend/target/navispace.jar` repaquetado por Spring Boot 4.1.3.
- Árbol efectivo (`dependency:tree`): Spring Framework 7.0.11, HikariCP 7.0.2, Flyway 12.4.0, PostgreSQL JDBC 42.7.14, ArchUnit 1.5.1. Coincide con el BOM publicado.

**Cambio aplicado.** `LivenessTest` comparaba el cuerpo de `/actuator/health` con `{"status":"DOWN"}` exacto. Spring Boot 4.1 añade la clave `groups`, por lo que la aserción fallaba sin defecto de la aplicación. Se sustituyó por una comprobación de estado que no fija la forma exacta del JSON.

## 16. Frontend verificado

- `frontend/package-lock.json` generado con npm 11.21.3 y `engine-strict=true`: 51 888 bytes, `lockfileVersion 3`, 74 paquetes auditados, 0 vulnerabilidades.
- `npm ci` → 73 paquetes instalados.
- `npm run typecheck` → sin errores.
- `npm test` (Vitest 5.1.2) → 1 archivo, 2 pruebas aprobadas.
- `npm run build` → `dist/` generado (JS 257,84 kB, CSS 0,19 kB). Rolldown emite un aviso no fatal sobre la directiva `"use client"` de `react-router`, no es un fallo de compilación.

## 17. Compose revisado

`docker-compose.exe config --quiet` → código 0 en la configuración base y en el overlay `compose.dev.yaml`.

| Servicio | Imagen | Puertos publicados | Redes | Depende de |
| --- | --- | --- | --- | --- |
| `db` | `postgis/postgis:18-3.7@sha256:f436a4af…b3599c` | ninguno | `data` | — |
| `migrate` | construcción local | ninguno | `data` | `db` |
| `backend` | construcción local | ninguno | `data`, `web` | `db`, `migrate` |
| `edge` | construcción local | `8080` | `web` | `backend` |

La imagen de base queda fijada por digest y las redes `data` y `web` permanecen separadas.

## 18. Docker bloqueado (causa concreta)

- `docker context show` → `default`.
- `docker info` → `open //./pipe/docker_engine: El sistema no puede encontrar el archivo especificado`.
- `docker compose version` como subcomando → no disponible; el plugin existe en `resources\cli-plugins\docker-compose.exe` y se invocó por ruta absoluta.
- `wsl.exe --status` → «WSL2 no se puede iniciar porque la virtualización no está habilitada en esta máquina».
- `wsl.exe --list --verbose` → sin distribuciones instaladas.

El impedimento no es la instalación de Docker: la virtualización por hardware está deshabilitada en el firmware y no hay distribución WSL2. Habilitarla exige la BIOS/UEFI del equipo y una intervención local autorizada. Por eso siguen **sin verificar** PostgreSQL 18.7, PostGIS 3.7.0, el digest en ejecución, los roles técnicos, `flyway migrate`/`validate`, JDBC, el arranque del backend, la carga del frontend en Caddy, el enrutamiento y las sondas HTTP expuestas.

**Comprobación estática del registro.** Sin motor local se consultó el registro de Docker Hub. El tag `18-3.7` publica un índice con `linux/amd64 -> sha256:f436a4af5c16c778c33f3f50e2ad8bbd34c1399503f749d54bbd16d221b3599c`, que coincide exactamente con el digest fijado en Compose. La configuración de esa imagen declara `PG_MAJOR=18`, `PG_VERSION=18.7-1.pgdg13+5` y `POSTGIS_VERSION=3.7.0+dfsg-2.pgdg13+1`. El pin es válido para `linux/amd64`; una plataforma ARM requeriría otro digest.

## 19. Git resuelto

- No existía `.git/index.lock`.
- La causa real era `dubious ownership`: `.git` pertenece a `DESKTOP-MF8ERLA/CodexSandboxOffline` y la sesión actual es `DESKTOP-MF8ERLA/Cinthya`.
- El directorio `.git` es escribible por la sesión actual (se creó y eliminó un archivo de prueba).
- Se operó con `git -c safe.directory=<ruta>` por invocación, sin alterar la configuración global ni permisos del sistema.
- Revisión previa: `git status`, `add --dry-run --all`, `diff --cached --check` sin errores de espacios, `.env`, `.secrets/` y `.local/` fuera del índice, `backend/mvnw` con bit `100755`.
- Nuevo escaneo sobre 49 archivos: sin claves privadas, tokens de GitHub, identificadores AWS ni cadenas de conexión con contraseña.
- Commit local de inicialización en `main`: 48 archivos y 3256 inserciones, ampliado con este informe. El SHA final se comunica en la entrega, porque cualquier edición posterior de este archivo lo modifica.

Para operar Git sin el sufijo `-c`, el usuario debe ejecutar una vez en su terminal:

```powershell
git config --global --add safe.directory 'C:/Users/Cinthya/Documents/Proyectos/Arquitectura de Software/NaviSpace'
```

## 20. OpenAPI y Jira bloqueados

- El MCP de Atlassian solo tiene concedido `uce-group-webprogramming.atlassian.net`.
- `getJiraIssue` y `getConfluenceContent` sobre `navispace-atlassian-net.atlassian.net` responden: «Cloud id: 3b35f659-… isn't explicitly granted by the user».
- La consulta HTTP directa a la página 589829 devuelve la pantalla de inicio de sesión de Atlassian.

En consecuencia, `docs/api/openapi.yaml` **no se creó**: no se dispone de los seis bloques de la sección 26 ni de su hash. No se generó un archivo aproximado ni se transcribió de memoria. NAVI-3 tampoco pudo actualizarse.

Criterios que quedan por comprobar cuando exista acceso: 174 980 bytes, 5869 líneas, OpenAPI 3.1.2, revisión 0.1.1, 35 rutas, 54 operaciones, 88 esquemas y SHA-256 `ff82c8aeccdf9dc79ad5157007256546ee2bf25c8498afe509702fc4aee371db`.

## 21. GitHub

- Repositorio accesible como `ByDarwinT`.
- `list_commits` devuelve `409 Git Repository is empty`; no hay ramas.
- No se publicó nada: la publicación queda condicionada a resolver el OpenAPI y verificar Docker.
- GitHub Actions no se ejecutó.

## 22. Estado consolidado

| Área | Estado |
| --- | --- |
| Backend: compilación, pruebas, ArchUnit, árbol | **Verificado** |
| Frontend: lockfile, `npm ci`, typecheck, Vitest, build | **Verificado** |
| Compose base y dev | **Verificado** |
| Escaneo de secretos e índice Git | **Verificado** |
| Commit local de inicialización en `main` | **Verificado** |
| PostgreSQL/PostGIS, Flyway, JDBC, Caddy, Actuator HTTP | **Bloqueado** por virtualización deshabilitada |
| OpenAPI normativo | **Bloqueado** por acceso a Confluence |
| Actualización de Jira NAVI-3 | **Bloqueado** por acceso a Jira |
| Publicación en GitHub y CI | **Pendiente**, condicionada a lo anterior |
| RR-01 a RR-10, HA-01, HA-09, G0 | **Pendiente** de contraste con la fuente autorizada |
