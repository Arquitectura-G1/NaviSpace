# Contribuir a Navi Space

- Crea ramas desde `main` con la clave Jira y una descripción, por ejemplo `chore/NAVI-3-bootstrap` o `feat/NAVI-12-busqueda`.
- Usa commits pequeños y trazables con el formato `<tipo>(<ticket>): <resumen>`. Adjunta la evidencia local al ticket durante la integración autorizada.
- En revisión, comprueba alcance, ADR, DDD, contratos, dependencias, secretos y migraciones. Solicita revisión del equipo antes de integrar y documenta la aprobación de cualquier cambio normativo.
- Ejecuta las comprobaciones del [README](README.md). Si cambias la persistencia, añade las comprobaciones con PostgreSQL/PostGIS y valida Flyway. Registra los resultados reales y los casos que queden sin ejecutar.
- Mantén formato y código según `.editorconfig`. Versiona `package-lock.json` cuando cambie el árbol de npm usando la versión fijada. Revisa `git diff --cached` antes del commit.
