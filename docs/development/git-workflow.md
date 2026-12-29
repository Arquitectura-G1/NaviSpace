# Flujo de trabajo Git de Navi Space

Este documento describe la estrategia de ramas, protecciones, revisión y promoción del repositorio [Arquitectura-G1/NaviSpace](https://github.com/Arquitectura-G1/NaviSpace). Es de cumplimiento obligatorio para personas y agentes de IA.

## 1. Modelo de ramas

```text
feature/NAVI-10 ─┐
fix/NAVI-14 ─────┼─(PR + squash)──> develop ──(PR + merge commit)──> qa ──(PR + merge commit)──> main
docs/NAVI-17 ────┘
```

| Rama | Permanente | Función | Recibe PR desde | Merge a |
| --- | --- | --- | --- | --- |
| `main` | Sí | Producción | `qa` | — |
| `qa` | Sí | Validación / preproducción | `develop` | `main` |
| `develop` | Sí | Integración del Sprint | `feature/*`, `fix/*`, `refactor/*`, `docs/*`, `test/*`, `chore/*` con `NAVI-<numero>` | `qa` |

- `main` es la rama predeterminada y de producción.
- `develop` y `qa` son ramas permanentes; no se eliminan ni se recrean.
- Las ramas temporales se crean desde `develop` y se integran exclusivamente a `develop`.
- No se permite integrar directamente una rama temporal a `qa` o `main`.
- `chore/repository-governance` es una rama temporal excepcional para la configuración inicial de la gobernanza; solo puede abrir PR hacia `develop` y debe retirarse su excepción cuando termine la configuración.

## 2. Convenciones de nombres

### Ramas temporales

Formato exacto: `<tipo>/NAVI-<numero>`

| Tipo | Uso |
| --- | --- |
| `feature/NAVI-<numero>` | Nueva funcionalidad |
| `fix/NAVI-<numero>` | Corrección de errores |
| `refactor/NAVI-<numero>` | Refactorización sin cambio funcional |
| `docs/NAVI-<numero>` | Documentación |
| `test/NAVI-<numero>` | Pruebas |
| `chore/NAVI-<numero>` | Mantenimiento, configuración, dependencias |

- `<numero>` es el identificador numérico del ticket Jira (por ejemplo, `NAVI-10`).
- No se permiten espacios, sufijos descriptivos ni prefijos distintos (`feat/`, `hotfix/`, etc.).
- Ejemplos válidos: `feature/NAVI-10`, `fix/NAVI-14`, `docs/NAVI-17`.
- Ejemplos inválidos: `feature/NAVI-10-busqueda`, `feat/NAVI-10`, `feature/NAVI-abc`, `mi-rama`.

### Ramas permanentes y promociones

- `develop` → `qa`
- `qa` → `main`

El check **Branch Policy** valida automáticamente estas combinaciones en cada `pull_request` dirigido a `develop`, `qa` o `main`. En promociones a `qa` y `main`, además verifica que la rama de origen pertenezca al mismo repositorio y no a un fork.

## 3. Conventional Commits con identificador Jira

Formato:

```text
<tipo>(NAVI-<numero>): <resumen en imperativo>
```

Tipos permitidos: `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`.

Reglas:

- El asunto en minúsculas, imperativo, sin punto final y idealmente ≤ 72 caracteres.
- Siempre incluye la clave Jira `NAVI-<numero>` entre paréntesis.
- Un commit debe ser pequeño, trazable y corresponder al ticket.
- Ejemplos:
  - `feat(NAVI-10): agregar busqueda de espacios`
  - `fix(NAVI-14): corregir validacion de ruta`
  - `test(NAVI-16): cubrir calculo de ruta sin ia`
  - `chore(NAVI-10): promover develop a qa`

El squash de una rama temporal hacia `develop` debe conservar un título que cumpla este formato.

## 4. Procedimiento para crear una rama

```sh
git fetch origin
git switch develop
git pull --ff-only origin develop
git switch -c feature/NAVI-10 origin/develop
```

En PowerShell los comandos Git son equivalentes. Verifica siempre que la rama base sea `origin/develop` y no una rama desactualizada.

Antes de cada commit:

```sh
git status
git diff
git diff --cached
```

Comprueba que no haya secretos ni archivos no deseados.

## 5. Procedimiento para abrir un PR

1. Publica la rama:
   ```sh
   git push -u origin feature/NAVI-10
   ```
2. Abre el PR hacia la rama que corresponda (`develop`, o promociones `develop` → `qa` / `qa` → `main`).
3. Completa la plantilla `.github/pull_request_template.md`:
   - Identificador de Jira.
   - Objetivo.
   - Cambios realizados.
   - Archivos y módulos afectados.
   - Pruebas ejecutadas.
   - Evidencias.
   - Impacto en arquitectura.
   - Impacto en base de datos.
   - Impacto en API.
   - Riesgos.
   - Checklist de revisión.
4. Usa un título Conventional Commits con `NAVI-<numero>`.
5. Espera a que se ejecuten los checks obligatorios.
6. Solicita revisión humana a otra persona con permiso de escritura.
7. Responde todos los comentarios y resuélvelos antes del merge.
8. Una persona revisora autorizada realiza el merge. Nunca lo hace una IA de forma autónoma.

### Checks obligatorios

Los nombres efectivos de los checks son:

| Check | Workflow | Qué valida |
| --- | --- | --- |
| `Branch Policy` | `.github/workflows/branch-policy.yml` | Combinación de rama origen/destino y mismo repositorio en promociones |
| `Backend · Maven, ArchUnit y pruebas` | `.github/workflows/ci.yaml` | Maven Wrapper, JDK 25, dependencias, pruebas, ArchUnit |
| `Frontend · npm, TypeScript, Vitest y build` | `.github/workflows/ci.yaml` | Node/npm fijados, `npm ci`, TypeScript, Vitest y build Vite |
| `Docker · PostgreSQL/PostGIS, Flyway, sondas y Caddy` | `.github/workflows/ci.yaml` | Compose, PostgreSQL/PostGIS, Flyway, backend, Actuator, Caddy y `PostgisTest` |

## 6. Protecciones de ramas (rulesets)

| Ruleset | Rama | Aprobaciones | Aprobaciones obsoletas | Conversaciones resueltas | Checks de CI | Bloquea borrado | Bloquea force push | Bypass | Aplica a admins |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `NaviSpace - Develop` | `develop` | 1 | Sí | Sí | 3 checks de CI | Sí | Sí | Ninguno | Sí |
| `NaviSpace - QA` | `qa` | 1 | Sí | Sí | 3 checks de CI | Sí | Sí | Ninguno | Sí |
| `NaviSpace - Production` | `main` | 2 | Sí | Sí | 3 checks de CI | Sí | Sí | Ninguno | Sí |

- Las reglas se aplican también a administradores porque no existen actores de bypass.
- `Branch Policy` se incorpora como check obligatorio en cada rama de destino cuando el workflow ya existe en la rama de origen y ha reportado éxito; no se exige antes para no bloquear la integración inicial.
- No se exige historial lineal en las ramas de promoción para permitir merge commits.
- No se configura auto-merge ni borrado automático de ramas permanentes.

## 7. Responsabilidades del autor y del revisor

### Autor

- Definir alcance y riesgos del cambio.
- Cumplir arquitectura V1, OpenAPI y reglas de dependencias.
- Ejecutar las pruebas obligatorias y adjuntar evidencias reales.
- Mantener el PR actualizado y responder comentarios.
- No aprobar su propio PR ni pedir a una IA que lo apruebe o fusione.
- No subir secretos ni datos sensibles.

### Revisor

- Tener permiso `write` o superior en el repositorio; sin ese permiso la aprobación no es válida.
- Revisar el diff completo y la última versión tras cada push.
- Verificar pruebas, evidencias, arquitectura, OpenAPI, migraciones y seguridad.
- Solicitar cambios cuando sea necesario y resolver conversaciones solo cuando estén atendidas.
- No aprobar su propio trabajo ni permitir el merge con checks pendientes o fallidos.
- Realizar el merge solo cuando se cumplan todas las reglas.

## 8. Pruebas obligatorias

Ejecuta las comprobaciones del [README](../../README.md) y registra comandos, resultados, fallos y omisiones.

| Ámbito | Comandos mínimos |
| --- | --- |
| Backend (`backend/`) | `./mvnw verify`, `./mvnw dependency:tree` (Windows: `.\mvnw.cmd ...`) |
| Frontend (`frontend/`) | `npm ci`, `npm run typecheck`, `npm test`, `npm run build` |
| Persistencia (si aplica) | Flyway, PostgreSQL/PostGIS, `PostgisTest` |
| Despliegue (si aplica) | `docker compose ... config`, build, arranque, sondas Actuator, Caddy |

No se deben deshabilitar pruebas ni reducir su alcance para conseguir un check verde.

## 9. Estrategia de merge

- **Ramas temporales → `develop`**: preferentemente **Squash and merge**. Mantiene un historial limpio en integración y conserva la trazabilidad Jira en el título.
- **`develop` → `qa`**: **Create a merge commit**. Preserva la ancestría y evita conflictos recurrentes.
- **`qa` → `main`**: **Create a merge commit**. Conserva la relación entre QA y producción.
- No se exige historial lineal en `develop`, `qa` ni `main`.
- No se eliminan automáticamente `develop` ni `qa`.
- No se usa rebase para reescribir ramas permanentes ni se hace force push.

## 10. Resolución de conflictos

### Conflicto en una rama temporal

1. Actualiza `develop` y fusiona `origin/develop` en tu rama:
   ```sh
   git fetch origin
   git switch feature/NAVI-10
   git merge origin/develop
   ```
2. Resuelve conflictos archivo por archivo, sin descartar cambios ajenos sin revisarlos.
3. Ejecuta las pruebas obligatorias.
4. Confirma y publica:
   ```sh
   git add <archivos-resueltos>
   git commit -m "fix(NAVI-10): resolver conflictos con develop"
   git push
   ```
5. Si ya había aprobaciones, GitHub las invalidará por el push nuevo; solicita revisión otra vez.

Evita rebase + force push después de que el PR tenga revisión. Si necesitas rebase antes de revisión, usa `--force-with-lease` únicamente en tu rama temporal y nunca en `main`, `qa` o `develop`.

### Conflicto en una promoción

1. No hagas rebase ni force push sobre `qa`, `main` o `develop`.
2. Resuelve el conflicto en la rama de promoción o mediante una rama `fix/NAVI-<numero>` que replique la resolución y se integre primero a `develop`.
3. Si el conflicto se resuelve en el merge commit de promoción, replica esa resolución en `develop` con un PR `fix/NAVI-<numero>` para que las tres ramas permanentes converjan y el conflicto no reaparezca en la siguiente promoción.
4. Documenta la resolución y las pruebas ejecutadas en el PR de promoción.
5. Repite la promoción en orden: `develop` → `qa` → `main`.

## 11. Manejo de divergencias entre ramas permanentes

Las ramas permanentes no deben divergir en contenido. Para evitarlo:

- Promociona siempre en orden `develop` → `qa` → `main`.
- No hagas commits directos ni merges locales a `main`, `qa` o `develop`.
- No uses squash en promociones: el merge commit mantiene la ancestría.
- No elimines ni recrees `develop` o `qa`.
- Promociona con frecuencia (por Sprint o por bloque de tareas) para reducir conflictos.
- Antes de promover, verifica que la rama origen contenga todo lo integrado en la rama destino. Si `main` o `qa` tienen contenido que no está en `develop`, detén la promoción y corrige la causa raíz.

Si se detecta divergencia:

1. No resetees ni hagas force push sobre ramas permanentes.
2. Identifica los commits o resoluciones presentes en `qa`/`main` que falten en `develop`.
3. Crea una rama `fix/NAVI-<numero>` desde `develop`, replica allí la corrección o el revert necesario y ábrela como PR hacia `develop`.
4. Integra con squash y promueve en orden `develop` → `qa` → `main`.
5. Registra la causa y la acción correctiva en Jira y en el PR.

## 12. Promoción hacia QA y producción

### `develop` → `qa`

- Requisitos: 1 aprobación válida, conversaciones resueltas, `Branch Policy` y los tres checks de CI en verde, sin aprobaciones obsoletas.
- Título sugerido: `chore(NAVI-<numero>): promover develop a qa`.
- Merge: **Create a merge commit**.
- Evidencia: alcance incluido, checks de CI, pruebas y cualquier validación adicional.

### `qa` → `main`

- Requisitos: 2 aprobaciones válidas, conversaciones resueltas, `Branch Policy` y los tres checks de CI en verde, sin aprobaciones obsoletas.
- Título sugerido: `chore(NAVI-<numero>): promover qa a main`.
- Merge: **Create a merge commit**.
- Evidencia: validación en QA, riesgos conocidos y confirmación de que el alcance está aprobado.

## 13. Procedimiento de corrección de errores

1. Crea `fix/NAVI-<numero>` desde `develop` sincronizada.
2. Añade una prueba que reproduzca el fallo y corrige la causa.
3. Ejecuta las pruebas obligatorias y documenta el antes/después.
4. Abre PR hacia `develop`, obtén 1 aprobación y fusiona con squash.
5. Promueve `develop` → `qa` y luego `qa` → `main`.
6. Si el fallo es urgente en producción, no se salta el flujo: se prioriza el PR `fix` y las promociones, documentando la urgencia en Jira.
7. Para revertir, usa una rama `fix/NAVI-<numero>` o `chore/NAVI-<numero>` con commit `revert(...)` y sigue el flujo normal.

## 14. Prohibiciones

- Aprobar el propio trabajo.
- Efectuar merges autónomos mediante IA, auto-merge o cualquier automatización que eluda la revisión humana.
- Hacer commits directos o force push a `main`, `qa` o `develop`.
- Eliminar `develop` o `qa`.
- Subir secretos, tokens, contraseñas, claves o archivos de entorno reales.
- Modificar el OpenAPI normativo sin acuerdo formal y trazabilidad.
- Alterar la arquitectura V1 o las capas definidas sin ADR aprobado.
- Deshabilitar pruebas o reducir su alcance para pasar la CI.
- Invitar usuarios o cambiar permisos como parte de un PR de código.

## 15. Permisos de revisión

Las aprobaciones solo son válidas si provienen de personas con permiso `write`, `maintain` o `admin` en el repositorio. Las cuentas con permiso `read` o `triage` pueden participar en la revisión con comentarios, pero sus aprobaciones no cuentan para el mínimo de aprobaciones exigido por los rulesets. La administración del repositorio debe verificar que cada integrante que revise tenga permisos suficientes antes de iniciar el Sprint.
