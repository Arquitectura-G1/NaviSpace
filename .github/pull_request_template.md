## Identificador de Jira

<!-- Clave del ticket, por ejemplo NAVI-10. Todo PR debe tener un ticket asociado. -->

- Ticket: `NAVI-`

## Objetivo

<!-- Qué problema resuelve o qué necesidad cubre este cambio, en una o dos frases. -->

## Cambios realizados

<!-- Lista breve y concreta de los cambios. Indica si es integración a develop, promoción a qa o promoción a main. -->

-

## Archivos y módulos afectados

<!-- Capas y módulos de la arquitectura V1 (presentation, application, domain, infrastructure, bootstrap, frontend, deployment, docs). -->

-

## Pruebas ejecutadas

<!-- Comandos reales ejecutados y su resultado. No inventes evidencias ni omitas fallos u omisiones. -->

| Comprobación | Comando | Resultado |
| --- | --- | --- |
| Backend (Maven, ArchUnit, pruebas) | `./mvnw verify` | Pendiente / Éxito / Fallo |
| Frontend (TypeScript, Vitest, build) | `npm run typecheck && npm test && npm run build` | Pendiente / Éxito / Fallo |
| Docker/PostGIS/Flyway/Caddy (si aplica) | `docker compose ...` | No aplica / Éxito / Fallo |
| CI de GitHub Actions | Checks del PR | Pendiente / Éxito / Fallo |

## Evidencias

<!-- Enlaces a ejecuciones de CI, capturas, informes, salida de pruebas o referencia al ticket Jira. No adjuntes secretos. -->

-

## Impacto en arquitectura

<!-- Indica si respeta la arquitectura V1 y ADR-001/ADR-002. Describe dependencias nuevas entre capas o justifica "Sin impacto". -->

- [ ] Sin impacto
- [ ] Con impacto (describir y justificar):

## Impacto en base de datos

<!-- Migraciones Flyway, cambios de esquema, PostGIS, datos, roles. Si no aplica, indicarlo. -->

- [ ] No aplica
- [ ] Incluye migración Flyway y validación con PostgreSQL/PostGIS:

## Impacto en API

<!-- Cambios en docs/api/openapi.yaml o endpoints. Todo cambio de OpenAPI requiere acuerdo formal del equipo y trazabilidad. -->

- [ ] No aplica
- [ ] Cambio en OpenAPI acordado y documentado:

## Riesgos

<!-- Riesgos técnicos, operativos o de seguridad y cómo se mitigan. -->

-

## Checklist de revisión

- [ ] El PR tiene identificador Jira y sigue Conventional Commits con `NAVI-<numero>`.
- [ ] La rama de origen y el destino cumplen la política de ramas (`Branch Policy`).
- [ ] El alcance corresponde al ticket y no incluye cambios ajenos.
- [ ] Se respetó la arquitectura V1 y las capas definidas en `AGENTS.md`.
- [ ] Se respetó el OpenAPI normativo o se documentó el acuerdo formal del equipo.
- [ ] Las pruebas obligatorias se ejecutaron y sus resultados están registrados.
- [ ] Los checks de CI requeridos están en verde.
- [ ] No se subieron secretos, credenciales ni archivos `.env`/`.secrets`.
- [ ] El autor no aprobó su propio PR ni solicitó un merge autónomo a una IA.
- [ ] Las conversaciones de revisión están resueltas.
- [ ] El revisor humano tiene permisos de escritura y revisó la última versión del diff.
