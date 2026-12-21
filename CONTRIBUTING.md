# Contribuir a Navi Space

Este documento resume las reglas de colaboración del repositorio. El procedimiento detallado, los ejemplos de comandos y el manejo de divergencias están en [docs/development/git-workflow.md](docs/development/git-workflow.md).

## Principios obligatorios

- **Sin revisión humana no hay integración.** Todo cambio entra mediante Pull Request (PR) y requiere al menos una aprobación válida de otra persona con permiso de escritura (`write`) o superior en el repositorio.
- **Prohibido aprobar el propio trabajo.** Ninguna persona puede aprobar su propio PR. Las aprobaciones de la IA o de cuentas sin permisos suficientes no cuentan.
- **Prohibido el merge autónomo mediante IA.** Los agentes de IA pueden preparar ramas, commits, pruebas y descripciones, pero no pueden aprobar, fusionar, habilitar auto-merge ni saltar protecciones. El merge lo realiza una persona revisora autorizada después de verificar los checks.
- **Prohibido subir secretos.** No se versionan contraseñas, tokens, claves privadas, archivos `.env`, `.secrets/` ni credenciales reales. Usa `.env.example` y `deployment/scripts/init-secrets.mjs` para secretos efímeros locales.
- **Respetar el OpenAPI y la arquitectura V1.** Mantén el contrato normativo en `docs/api/openapi.yaml`; cualquier cambio requiere acuerdo formal del equipo y trazabilidad. Respeta las capas `presentation`, `application`, `domain`, `infrastructure` y `bootstrap`, y los ADR-001/ADR-002.
- **Trabajar con un ticket Jira.** Usa la clave `NAVI-<numero>` en la rama, en los commits y en la evidencia del PR.

## Estrategia de ramas

| Rama | Tipo | Propósito | Origen permitido | Destino de PR |
| --- | --- | --- | --- | --- |
| `main` | Permanente / producción | Código desplegable y aprobado | `qa` | — |
| `qa` | Permanente / calidad | Validación previa a producción | `develop` | `main` |
| `develop` | Permanente / integración | Integración continua del Sprint | Ramas temporales | `qa` |
| `feature/NAVI-<numero>` | Temporal | Nueva funcionalidad | `develop` | `develop` |
| `fix/NAVI-<numero>` | Temporal | Corrección de errores | `develop` | `develop` |
| `refactor/NAVI-<numero>` | Temporal | Refactorización sin cambio funcional | `develop` | `develop` |
| `docs/NAVI-<numero>` | Temporal | Documentación | `develop` | `develop` |
| `test/NAVI-<numero>` | Temporal | Pruebas | `develop` | `develop` |
| `chore/NAVI-<numero>` | Temporal | Tareas de mantenimiento o configuración | `develop` | `develop` |

`chore/repository-governance` es una excepción temporal permitida únicamente para configurar la gobernanza inicial del repositorio con destino `develop`.

Combinaciones permitidas por el check **Branch Policy**:

- `feature/NAVI-<numero>`, `fix/NAVI-<numero>`, `refactor/NAVI-<numero>`, `docs/NAVI-<numero>`, `test/NAVI-<numero>` o `chore/NAVI-<numero>` → `develop`
- `chore/repository-governance` → `develop` (temporal)
- `develop` → `qa`
- `qa` → `main`

Cualquier otra combinación es rechazada. En promociones a `qa` y `main`, la rama de origen debe pertenecer al mismo repositorio (no se aceptan forks). `<numero>` debe contener solo dígitos.

## Convenciones de nombres y commits

- Ramas temporales: `<tipo>/NAVI-<numero>`, sin espacios ni sufijos adicionales. Ejemplos: `feature/NAVI-10`, `fix/NAVI-14`, `docs/NAVI-17`.
- Commits: Conventional Commits con identificador Jira: `<tipo>(NAVI-<numero>): <resumen imperativo>`.
  - Tipos permitidos: `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`.
  - Ejemplos: `feat(NAVI-10): agregar busqueda de espacios`, `fix(NAVI-14): corregir validacion de ruta`, `docs(NAVI-17): documentar flujo de ramas`.
  - El título del PR debe seguir el mismo formato cuando aplique; el squash de una rama temporal hacia `develop` debe conservar la clave Jira.
- Títulos de promoción: `chore(NAVI-<numero>): promover develop a qa` o `chore(NAVI-<numero>): promover qa a main`, usando el ticket del Sprint o de release correspondiente.

## Procedimiento para crear una rama

1. Sincroniza `develop` sin reescribir historia:
   ```sh
   git fetch origin
   git switch develop
   git pull --ff-only origin develop
   ```
2. Crea la rama temporal desde `develop`:
   ```sh
   git switch -c feature/NAVI-10 origin/develop
   ```
3. Trabaja en commits pequeños y trazables con el formato indicado.
4. Antes de subir, revisa el diff y la ausencia de secretos:
   ```sh
   git diff --cached
   git status
   ```
5. Publica la rama (sin force push):
   ```sh
   git push -u origin feature/NAVI-10
   ```

No hagas commits directos a `main`, `qa` ni `develop`. No uses force push ni elimines ramas permanentes.

## Procedimiento para abrir un PR

1. Abre el PR desde tu rama temporal hacia `develop` (o `develop` → `qa`, o `qa` → `main` según corresponda).
2. Usa la plantilla [.github/pull_request_template.md](.github/pull_request_template.md) y completa todas sus secciones: Jira, objetivo, cambios, archivos/módulos, pruebas, evidencias, impactos, riesgos y checklist.
3. Verifica que se ejecuten y aprueben los checks obligatorios:
   - `Branch Policy`
   - `Backend · Maven, ArchUnit y pruebas`
   - `Frontend · npm, TypeScript, Vitest y build`
   - `Docker · PostgreSQL/PostGIS, Flyway, sondas y Caddy`
4. Solicita revisión humana a otro integrante con permiso de escritura. No te autoapruebes.
5. Responde y resuelve todas las conversaciones. Si haces cambios nuevos, las aprobaciones previas se invalidan y debes solicitar revisión nuevamente.
6. El merge lo realiza una persona revisora autorizada:
   - Ramas temporales → `develop`: **Squash and merge** (preferido).
   - `develop` → `qa`: **Create a merge commit**.
   - `qa` → `main`: **Create a merge commit**.
7. No elimines automáticamente `develop` ni `qa`. Las ramas temporales pueden eliminarse después del merge.

## Responsabilidades del autor

- Mantener el PR acotado al ticket Jira y describir con precisión alcance, riesgos e impactos.
- Ejecutar y registrar las pruebas obligatorias, incluyendo las que no apliquen y por qué.
- Respetar la arquitectura V1, el OpenAPI normativo y las reglas de dependencias.
- Verificar que no se filtren secretos y que el diff sea el esperado.
- Atender comentarios, resolver conversaciones y volver a solicitar revisión tras cambios.
- No aprobar su propio PR ni pedir a una IA que apruebe o fusione.
- Reportar bloqueos, fallos y pruebas no ejecutadas con transparencia.

## Responsabilidades del revisor

- Tener permiso de escritura (`write`) o superior para que su aprobación sea válida.
- Revisar la última versión del diff, no solo la descripción.
- Comprobar alcance, arquitectura, OpenAPI, migraciones Flyway/PostGIS, dependencias y ausencia de secretos.
- Verificar que las pruebas y evidencias sean reales y suficientes; solicitar cambios si hay dudas.
- Resolver conversaciones solo cuando el comentario esté atendido.
- No aprobar trabajo propio ni permitir merges con checks fallidos o pendientes.
- Aprobar únicamente cuando el PR cumpla este documento.

## Pruebas obligatorias

Ejecuta las comprobaciones del [README](README.md) y registra comandos, resultados, fallos y omisiones. Como mínimo:

- **Backend** (`backend/`): `./mvnw verify` y `./mvnw dependency:tree`. En Windows: `.\mvnw.cmd verify` y `.\mvnw.cmd dependency:tree`. Incluye pruebas unitarias y ArchUnit.
- **Frontend** (`frontend/`): `npm ci`, `npm run typecheck`, `npm test` y `npm run build`. En PowerShell usa `npm.cmd`.
- **Persistencia** (si cambias esquema, migraciones o consultas): valida Flyway y PostgreSQL/PostGIS con `PostgisTest` según el manual del backend y `deployment/README.md`.
- **Docker Compose** (si cambias despliegue, Caddy o contenedores): valida `docker compose config`, construcción, arranque, sondas Actuator y enrutamiento según corresponda.
- **CI**: espera a que pasen los tres jobs de `.github/workflows/ci.yaml` y `Branch Policy`. No deshabilites pruebas ni reduzcas su alcance para obtener verde.

## Resolución de conflictos

- Actualiza tu rama con `origin/develop` mediante merge (no rebases ramas ya revisadas si puedes evitarlo):
  ```sh
  git fetch origin
  git switch feature/NAVI-10
  git merge origin/develop
  ```
- Resuelve los conflictos en local, ejecuta de nuevo las pruebas obligatorias y publica con `git push` normal.
- Si ya existían aprobaciones, al subir código nuevo se invalidan; solicita revisión nuevamente.
- Nunca hagas force push sobre `main`, `qa` o `develop`, ni reescribas su historia.
- En promociones, no uses rebase ni exijas historial lineal: el merge commit preserva la ancestría entre ramas permanentes.
- Si una promoción requiere resolver un conflicto, documenta la decisión en el PR y replica la resolución en `develop` mediante una rama `fix/NAVI-<numero>` para evitar que el conflicto reaparezca. El procedimiento completo está en [docs/development/git-workflow.md](docs/development/git-workflow.md).

## Promoción hacia QA y producción

1. Integra primero todas las tareas del Sprint en `develop` mediante PR con squash y revisión humana.
2. Verifica que `develop` tenga CI en verde y que el alcance de la promoción esté documentado.
3. Abre PR `develop` → `qa` con el título de promoción, evidencia de pruebas y checklist. Requiere 1 aprobación, conversaciones resueltas, `Branch Policy` y los tres checks de CI. Fusiona con **merge commit**.
4. Valida en `qa` lo necesario para la entrega. Después abre PR `qa` → `main` con evidencia de la validación en QA. Requiere 2 aprobaciones, conversaciones resueltas, `Branch Policy` y los tres checks de CI. Fusiona con **merge commit**.
5. No promociones directamente desde ramas temporales a `qa` o `main`, ni uses squash en promociones.
6. No elimines `develop` ni `qa` al fusionar.

## Procedimiento de corrección de errores

1. Crea `fix/NAVI-<numero>` desde `develop` (sincronizada con `origin/develop`).
2. Corrige el error con una prueba que lo reproduzca y evite regresiones.
3. Abre PR hacia `develop` con evidencia del fallo y de la corrección; requiere 1 aprobación y checks en verde; fusiona con squash.
4. Promueve `develop` → `qa` y luego `qa` → `main` siguiendo el procedimiento de promoción.
5. Si el error es urgente en producción, no hagas commits directos a `main`: aplica la corrección por el mismo flujo (`fix` → `develop` → `qa` → `main`) y documenta la urgencia en Jira.
6. Para revertir un cambio, usa una rama `fix/NAVI-<numero>` o `chore/NAVI-<numero>` con un commit `revert(...)` y sigue el flujo normal de PR.

## Permisos y aprobaciones

- Solo las aprobaciones de personas con permiso `write`, `maintain` o `admin` en el repositorio son válidas para los checks de revisión obligatoria.
- Las cuentas con permiso `read`/`triage` pueden comentar y abrir PR, pero sus aprobaciones no cuentan para el mínimo requerido.
- No se modifican permisos de colaboradores ni se invitan usuarios como parte de este flujo; cualquier cambio de acceso lo gestiona la administración del repositorio.

## Referencias

- [Flujo de trabajo Git detallado](docs/development/git-workflow.md)
- [Instrucciones para agentes de IA](AGENTS.md)
- [README del proyecto](README.md)
- [OpenAPI normativo](docs/api/openapi.yaml)
