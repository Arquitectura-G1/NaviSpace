# NAVI-25 · Comparación del monolito por capas y el monolito modular

## Alcance de la prueba del 29 de diciembre de 2026

La [HU-V2-04](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/6881285) conserva el contrato de V1 y añade límites por contexto. Se compararon dos JAR ejecutables, uno por versión y de forma consecutiva, sobre la misma base aislada de PostgreSQL/PostGIS con Flyway V4.

- V1 corresponde al tag `v1-monolito-capas` en `b1539ccc704bd9185ecd78d32710c0dbeb250fa0`. Su árbol coincide con QA en `7e60993`.
- La rama de pruebas parte de `develop` en `c870efb9187055eb25be36a5319905694c431e7c`, con BC02 integrado.
- La candidata V2 es un árbol local de prueba generado con `git merge-tree --write-tree c7956c882b2d0c7cc3582928d304e3e7ffb3eae6 190ba949fe50e54438c89b37906bf1105b0823d2` (PR #17 y #18). Se exportó con `git archive`, sin actualizar las ramas de los autores. Se añadieron únicamente las pruebas de NAVI-25 a esa copia para ejecutar Maven. Queda repetir la comparación con el SHA integrado de V2.

## Dependencias observadas

```mermaid
flowchart LR
  subgraph V1
    P[Presentación] --> A[Aplicación]
    A --> D[Dominio]
    I[Infraestructura] --> A
    I --> D
  end
  subgraph V2
    N[BC01 Navegación] -->|SpatialReader| S[BC02 Espacios]
    Q[BC03 Descubrimiento] -->|SpatialReader| S
    C[BC04 Institución · contratos]
  end
```

BC01 lee la red mediante `SpatialNavigationGraphRepository`. BC03 conserva la implementación por capas detrás de `discovery.api` y lee mediante `SpatialDiscoveryReader`. BC04 aporta contratos, sin atribuirle un servicio operativo. La paginación común `domain.catalog.PageRequest` queda fuera del grafo de contextos. Bootstrap ensambla las implementaciones. Cada versión conserva un proyecto Maven y un backend.

`ArchitectureTest` ejecuta las ocho reglas previas y añade el control de dependencias y ciclos incluso en los paquetes transitorios de descubrimiento y navegación. Solo se permite consumir la API de otro módulo. El control negativo `rejectsCrossModuleInternalAccessAndCyclesIndependently` importa las clases de prueba Left y Right. ArchUnit detecta los dos accesos internos y el ciclo Left → Right → Left. Si desaparece alguna infracción esperada, falla la prueba.

### Impacto de una restricción de movilidad

Como aproximación reproducible a añadir una restricción semejante a STEP_FREE, buscar en los dos árboles con `git grep -l -E 'STEP_FREE|stepFree' -- backend/src/main/java` o la misma expresión sobre los Java exportados. Se cuentan archivos que mencionan la restricción, no líneas modificadas ni tiempo ahorrado.

| Versión | Superficie observada | Interpretación |
| --- | --- | --- |
| V1 | 7 archivos en 4 capas, entre catálogo y navegación | La recepción, importación, lectura y cálculo se reparten entre las capas. No hay límites formales de módulos. |
| V2 candidata | 10 archivos en 2 de 4 módulos, 5 de navegación y 5 de espacios | Para una condición que requiere datos nuevos habría que revisar BC02 y BC01. No se observan referencias directas en BC03 o BC04. |

La mejora demostrada consiste en detectar automáticamente un cruce indebido. El recuento estático no demuestra una reducción de archivos ni mide el coste de un cambio futuro. Un código público nuevo también exigiría acuerdo formal de OpenAPI.

## Reproducción

1. Compilar por separado cada revisión con Java 25 y `./mvnw package` en su backend. Preparar una única [base sintética TEST-17](../../scripts/README.md) vacía, migrada a V4 y con `scripts/fixtures/route-test.sql` aplicado una vez. Configurar las credenciales de ejecución fuera de Git. Usar la URL JDBC de bucle local de `navispace_route_test` en `NAVI_DB_JDBC_URL`.
2. Desde la raíz de NAVI-25 ejecutar `node scripts/capture-contracts.mjs <raíz-V1> <raíz-V2> <directorio-nuevo>`. El script arranca cada JAR en un puerto local asignado por el sistema, resuelve los identificadores y conserva las respuestas y los archivos de entrada fuera de Git.
3. Definir `NAVI_PARITY_DIR` con la ruta absoluta del directorio nuevo y `NAVI_V2_CLASSES` con la de `backend/target/classes` de V2. Usar `NAVI_V2_ROOT=ec.navispace.modules` y `NAVI_V2_MODULES=navigation:api,spatial:api,discovery:api,institution:api`. Con las bases de integración aisladas del backend configuradas por separado, ejecutar `./mvnw verify dependency:tree` en el backend de NAVI-25. Sin esas variables, la comparación externa es condicional y el control del bytecode local sigue activo.
4. Comprobar que las dos pruebas de ModuleBoundaryTest y las tres de ContractParityTest se ejecutaron sin omisiones. Conservar los informes de Surefire. Repetir con la V2 integrada antes de cerrar el ticket.

## Resultados locales

- 92 pruebas del backend de NAVI-25 y 131 en la candidata con la suite añadida. Cero fallos, errores u omisiones. En frontend pasaron 187 pruebas, typecheck y build.
- Coincidieron los 11 pares de estado HTTP y cuerpo. Se conservaron identificadores, geometría, listas ordenadas y motivos. Solo se excluyeron el instante calculado y el identificador de la incidencia 422 después de validar sus formatos.
- Espacios, mapa, puntos, resolución del origen, búsqueda del laboratorio y del destino aislado dieron 200. La ruta sintética dio ROUTE_FOUND con 222,639 m y dos segmentos. El mismo acceso dio ALREADY_AT_DESTINATION. El destino aislado y STEP_FREE sin evidencia dieron NO_ROUTE. Un punto usado como lugar dio 422 con INVALID_ROUTE_SELECTION.
- Los SHA-256 del OpenAPI y de los tres GeoJSON del piloto coincidieron con V1. La comparación de archivos es independiente del ejercicio HTTP sintético. La verificación física de UCE-FICA corresponde a NAVI-27.
