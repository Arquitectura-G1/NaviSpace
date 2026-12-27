# NAVI-25 · Comparación del monolito por capas y el monolito modular

## Línea base

En develop 7d0be5b el bytecode de producción contiene el arranque y el migrador. ArchitectureTest comprueba ocho reglas en V1, entre ellas paquetes, independencia del dominio y ciclos. Las capas de negocio ausentes no aportan evidencia de comportamiento. ADR-001 y ADR-002 de la exportación 1.13 mantienen el proyecto Maven único y evitan colaboraciones recíprocas.

```mermaid
flowchart LR
  P[Presentación] --> A[Aplicación]
  A --> D[Dominio]
  I[Infraestructura] --> A
  I --> D
  B[Bootstrap] --> I
  B --> A
```

La [propuesta V2 de Confluence](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/6881285) v3 identifica cuatro límites. El diagrama muestra la dependencia explícita de CU02. NAVI-18, NAVI-20 y NAVI-23 aún deben concretar los paquetes públicos.

```mermaid
flowchart LR
  N[Navegación] -->|lectura de red| API
  subgraph G[Gestión espacial]
    API[Contrato público]
    I[Repositorios internos] --> API
  end
  N -. acceso prohibido .-> I
  D[Descubrimiento]
  C[Gestión institucional y comercial]
```

## Ejecución

La primera ejecución de CI falló en Docker por falta de ../docs/api/openapi.yaml. Compose proporciona docs/api como contexto de compilación adicional. Solo se copia el contrato a la etapa de pruebas, sin incluirlo en la imagen de ejecución. Si se construye el backend directamente desde la raíz usar `docker build --build-context api-contract=docs/api backend`.

Para HU-V2-04 conserva los GeoJSON realmente usados por cada ejecución bajo NAVI_PARITY_DIR/v1 y NAVI_PARITY_DIR/v2. El comparador verifica SHA-256 de buildings.geojson, points.geojson y edges.geojson frente a 7d0be5b antes de comparar respuestas. Un cambio de muestra exige otra línea base acordada. El control de integridad no acredita autorización de campo.

Para medir el coste de incorporar una misma restricción de movilidad, registra los SHA anterior y posterior en cada versión. Ejecuta `git diff --name-only <antes> <después> -- backend/src/main/java/ec/navispace`. En V1 agrupa por capa y responsabilidad de negocio, en V2 por módulo confirmado. Cuenta cada responsabilidad una vez y registra aparte cambios de ensamblaje. Pendiente de medir en las dos implementaciones.

Desde backend ejecutar `./mvnw verify`. Las clases left y right residen solo en test. Se espera que ArchUnit detecte ambos accesos internos y el ciclo. Un fallo del detector hace fallar la suite. ContractParityTest lee el OpenAPI real y prueba que el comparador detecte cambios de orden, estado y cobertura.

Para comparar una compilación modular externa indicar las tres variables siguientes antes de repetir verify.

- NAVI_V2_CLASSES apunta a clases compiladas de producción, sin tests.
- NAVI_V2_ROOT indica el paquete padre que contiene exclusivamente los módulos.
- NAVI_V2_MODULES enumera cada módulo y su paquete expuesto, por ejemplo `left:api,right:api`. Es una configuración de prueba. No establece la estructura de producción. Se rechazan módulos desconocidos, API ausentes y ciclos.

Para habilitar la comparación HTTP usar NAVI_PARITY_DIR con v2-openapi.yaml, v1.json y v2.json. Capturar las dos ejecuciones sobre el mismo conjunto autorizado de datos, UUID y peticiones. Guardar objetos JSON por operationId con campos status (entero HTTP) y body (objeto JSON). Incluir listPublicSpaces, getPublishedMap, listSelectablePoints, resolvePublicPoint, searchPublishedCatalog y calculateRoute. Añadir disconnected, samePoint e invalidSelection para CU02. El comparador conserva el orden de listas y solo excluye calculatedAt después de validar el instante. Usar capturas sin datos restringidos y conservar la evidencia fuera de Git.

| Comprobación | V1 | V2 |
| --- | --- | --- |
| Dependencias | Reglas existentes sobre la línea base | Requiere bytecode y límites acordados |
| Acceso interno y ciclos | Detector probado con casos deliberadamente inválidos | Pendiente de compilación |
| Contrato público | OpenAPI 0.1.1 | Pendiente de contrato y capturas |
| Comportamiento | Faltan casos integrados en develop | Pendiente de ejecutar los mismos casos |

No se ha migrado producción, creado módulos ni establecido equivalencia. La aprobación requiere confirmar la planificación vigente, ejecutar ambas versiones y adjuntar sus resultados con los respectivos SHA.
