# Instrucciones permanentes de Navi Space

- Trabaja con un ticket Jira y usa su clave en commits y evidencias. Lee el DDD 1.9 de Confluence, versión 10, como fuente normativa de casos de uso, lenguaje y reglas RR-01 a RR-10. Conserva esas reglas con sus identificadores y su redacción oficial cuando se incorporen al repositorio. La transcripción y comprobación de su contenido quedan pendientes del acceso autorizado a esa fuente. [DDD](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/819201)
- Aplica ADR-001 y ADR-002 de la arquitectura V1, revisión 1.13, versión 15. Mantén un único proyecto Maven y un único backend bajo `ec.navispace`. [Arquitectura V1](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/589829)
- Mantén las capas `presentation`, `application`, `domain` e `infrastructure`. Presentación depende de aplicación. Aplicación depende del dominio. Infraestructura implementa los contratos internos. Reserva `bootstrap` para configuración y ensamblaje. Evita ciclos y conserva el dominio independiente de Spring, HTTP y persistencia.
- Respeta el acceso público de visitantes y la autorización institucional de administradores. Mantén el cálculo de rutas independiente de la IA.
- Conserva el OpenAPI normativo en `docs/api/openapi.yaml`. Cualquier cambio requiere acuerdo formal del equipo y trazabilidad. Verifica integridad y estructura al importar una revisión.
- Fija las dependencias directas y respeta el BOM de Spring Boot. Documenta disponibilidad, compatibilidad y aprobación antes de sustituir versiones. Usa `JdbcClient` para el acceso a datos.
- Guarda los secretos fuera de Git y limita el acceso a informes, archivos cartográficos y datos según procedencia y licencia. Usa exclusivamente fuentes aprobadas para planos y datos institucionales.
- Ejecuta las pruebas pertinentes y reporta comandos, resultados, fallos, omisiones y bloqueos. Comprueba el diff y la ausencia de secretos antes de cada commit.
