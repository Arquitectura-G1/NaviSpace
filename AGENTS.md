# Instrucciones permanentes de Navi Space

- Trabaja con un ticket Jira y usa su clave en commits y evidencias. Lee el DDD 1.9 de Confluence, versión 10, como fuente normativa de casos de uso, lenguaje y reglas RR-01 a RR-10. Conserva esas reglas con sus identificadores y su redacción oficial cuando se incorporen al repositorio. La transcripción y comprobación de su contenido quedan pendientes del acceso autorizado a esa fuente. [DDD](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/819201)
- Aplica ADR-001 y ADR-002 de la arquitectura V1, revisión 1.13, versión 15. Mantén un único proyecto Maven y un único backend bajo `ec.navispace`. [Arquitectura V1](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/589829)
- Mantén las capas `presentation`, `application`, `domain` e `infrastructure`. Presentación depende de aplicación. Aplicación depende del dominio. Infraestructura implementa los contratos internos. Reserva `bootstrap` para configuración y ensamblaje. Evita ciclos y conserva el dominio independiente de Spring, HTTP y persistencia.
- Respeta el acceso público de visitantes y la autorización institucional de administradores. Mantén el cálculo de rutas independiente de la IA.
- Conserva el OpenAPI normativo en `docs/api/openapi.yaml`. Cualquier cambio requiere acuerdo formal del equipo y trazabilidad. Verifica integridad y estructura al importar una revisión.
- Fija las dependencias directas y respeta el BOM de Spring Boot. Documenta disponibilidad, compatibilidad y aprobación antes de sustituir versiones. Usa `JdbcClient` para el acceso a datos.
- Guarda los secretos fuera de Git y limita el acceso a informes, archivos cartográficos y datos según procedencia y licencia. Usa exclusivamente fuentes aprobadas para planos y datos institucionales.
- Ejecuta las pruebas pertinentes y reporta comandos, resultados, fallos, omisiones y bloqueos. Comprueba el diff y la ausencia de secretos antes de cada commit.

## Gobernanza de ramas y colaboración

- Lee `CONTRIBUTING.md` y `docs/development/git-workflow.md` antes de crear ramas, commits o Pull Requests.
- Trabaja siempre en una rama temporal permitida creada desde `develop`: `feature/NAVI-<numero>`, `fix/NAVI-<numero>`, `refactor/NAVI-<numero>`, `docs/NAVI-<numero>`, `test/NAVI-<numero>` o `chore/NAVI-<numero>`. No hagas commits directos a `main`, `qa` ni `develop`.
- Usa Conventional Commits con identificador Jira: `<tipo>(NAVI-<numero>): <resumen>`. No omitas la clave Jira ni el ticket asociado.
- Respeta las combinaciones de ramas permitidas: ramas temporales → `develop`, `develop` → `qa` y `qa` → `main`. El check `Branch Policy` rechaza cualquier otra combinación y exige que las promociones provengan del mismo repositorio.
- Completa `.github/pull_request_template.md` en cada PR, incluyendo pruebas, evidencias, impactos y riesgos reales.
- Ejecuta las pruebas obligatorias (backend con `./mvnw verify`, frontend con `npm run typecheck`, `npm test` y `npm run build`, y las validaciones de persistencia/despliegue cuando apliquen) y no deshabilites ni reduzcas pruebas para obtener verde.
- Respeta el OpenAPI normativo en `docs/api/openapi.yaml`: cualquier cambio requiere acuerdo formal del equipo y trazabilidad. No lo modifiques por iniciativa propia.
- Respeta la arquitectura V1 y sus capas (`presentation`, `application`, `domain`, `infrastructure`, `bootstrap`), así como ADR-001 y ADR-002. No introduzcas dependencias prohibidas entre capas.
- Nunca subas secretos, credenciales, tokens, claves privadas ni archivos `.env`/`.secrets` reales. Revisa `git diff` y `git diff --cached` antes de cada commit.
- **Prohibido aprobar el propio trabajo.** Un agente de IA no puede emitir aprobaciones, marcar revisiones como aprobadas ni sugerir que se apruebe un PR propio.
- **Prohibido efectuar merges autónomos mediante IA.** Los agentes no pueden fusionar Pull Requests, habilitar auto-merge, saltar checks, modificar rulesets ni hacer force push. El merge y la aprobación son responsabilidad exclusiva de una persona revisora autorizada.
- Ante conflictos, resuelve en la rama temporal con merge desde `origin/develop`, vuelve a ejecutar las pruebas y solicita nueva revisión; nunca reescribas `main`, `qa` o `develop`.
- No modifiques Jira ni Confluence como parte de la ejecución de tareas de código sin autorización expresa.

