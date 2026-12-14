# OpenAPI normativo

`openapi.yaml` reproduce el anexo normativo de la sección 26 de Confluence (Arquitectura V1, revisión 1.13, versión 15) sin reformatear, traducir ni corregir. Se incorporó desde la fuente autorizada el 2026-12-14.

```text
SHA-256   ff82c8aeccdf9dc79ad5157007256546ee2bf25c8498afe509702fc4aee371db
Tamaño    174980 bytes
Líneas    5869 (LF, sin BOM, UTF-8)
OpenAPI   3.1.2 · revisión del contrato 0.1.1
Contenido 35 rutas, 54 operaciones, 88 esquemas
```

Comprueba la integridad con `Get-FileHash docs/api/openapi.yaml -Algorithm SHA256` en PowerShell o `sha256sum docs/api/openapi.yaml` en Linux. `.gitattributes` fija `docs/api/openapi.yaml -text` para que Git no normalice los saltos de línea en Windows.

Validación estructural: las 113 referencias internas resuelven y un validador compatible con OpenAPI 3.1 acepta el documento. Los avisos del validador son de estilo (licencia, descripciones de etiquetas y exclusividad de `oneOf`). El contrato conserva los metadatos del borrador porque su aprobación consta en ARQ-V1-092; cualquier cambio requiere acuerdo formal del equipo y trazabilidad. [Arquitectura V1](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/589829)
