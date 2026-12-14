# OpenAPI normativo

OpenCode debe exportar el archivo original del anexo normativo de la sección 26 de Confluence y guardarlo como `docs/api/openapi.yaml`. El directorio local inicial estaba vacío.

Comprueba el SHA-256 antes de agregarlo y conserva los bytes incluso con Git en Windows. Usa `Get-FileHash docs/api/openapi.yaml -Algorithm SHA256` en PowerShell o `sha256sum docs/api/openapi.yaml` en Linux.

```text
ff82c8aeccdf9dc79ad5157007256546ee2bf25c8498afe509702fc4aee371db
```

Valida la estructura con soporte para OpenAPI 3.1.2 y confirma revisión `0.1.1`, 35 rutas, 54 operaciones HTTP, 88 esquemas y prefijo `/api/v1`. Registra los resultados en [NAVI-3-IM-01](../evidence/NAVI-3-IM-01.md). [Arquitectura V1](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/589829)
