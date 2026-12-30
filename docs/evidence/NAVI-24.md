# NAVI-24 · Comparación de CU02

Las clases de backend/src/test/java/ec/navispace/cu02 pertenecen al banco de pruebas. En `develop` c870efb existe `PedestrianRouter`. La interfaz hexagonal LeerRedPublicada todavía depende de NAVI-19 y NAVI-21. NetworkReader y RouteProbe son interfaces locales de prueba, pendientes de adaptación al contrato interno oficial. La implementación HTTP consume POST /api/v1/public/spaces/{spaceId}/routes/calculate del OpenAPI vigente en el repositorio.

## Reproducción y alcance

Ejecutar `./mvnw verify` desde backend. El adaptador en memoria conserva una instantánea inmutable por espacio y lugar. El lector alternativo invierte el orden de las aristas. ProductionRoute transforma los datos de prueba en NavigationGraph y llama al PedestrianRouter de producción. No implementa otro algoritmo de rutas. ArchUnit comprueba que el grafo y el algoritmo no dependan de los adaptadores, HTTP, JDBC, Spring ni Jackson. Una prueba HTTP local contrasta los siete casos con respuestas sintéticas reducidas a los campos comparados.

```mermaid
flowchart LR
  C[Casos CU02] --> P[RouteProbe]
  R[ProductionRoute] -. implementa .-> P
  H[Cliente HTTP] -. implementa .-> P
  R --> L[NetworkReader]
  R --> D[PedestrianRouter del repositorio]
  B[PostGIS de prueba] -. implementa .-> L
  M[Memoria] -. implementa .-> L
  O[Orden inverso] -. implementa .-> L
  H --> V[Entorno V2 o V3]
```

## Datos sintéticos comunes

La [historia HU-V3-04](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/7077892) v3 designa el puerto LeerRedPublicada. NAVI-21 define su firma y la instantánea. Este ensayo se limita al contrato local de pruebas hasta que se integre ese puerto.

Con NAVI_TEST_JDBC_URL y NAVI_TEST_DB_PASSWORD configurados para el rol de ejecución de una instancia PostGIS aislada, repite `./mvnw verify`. PostgisFixtureNetwork usa JdbcClient y una sola consulta sin escrituras. Reconstruye la red sintética mediante coordenadas planas en metros y calcula longitudes con ST_Length. El acceso desconectado permanece en la red aunque carezca de arcos. El mismo algoritmo ejecuta los siete casos con ambos lectores. Una excepción del lector se propaga y se distingue de NO_ROUTE.

```mermaid
flowchart LR
  REST[Adaptador HTTP] --> In[CalcularRuta]
  Core[CU02] -. implementa .-> In
  Core --> Out[LeerRedPublicada]
  DB[PostGIS] -. implementa .-> Out
  Mem[Memoria] -. implementa .-> Out
```

El diagrama representa el objetivo de V3. El ensayo con PostGIS real y datos sintéticos comprueba la sustitución del lector de prueba. Sigue pendiente medir el comportamiento del núcleo de NAVI-19 con el adaptador productivo de NAVI-21 y la referencia V2.

Solo en entornos aislados autorizados. Los UUID se forman con id(n) en Cu02ComparisonTest. Espacio 1, lugar 2 con acceso D y lugar 3 con acceso E desconectado. A,B,C,D,E corresponden a 10,11,12,13,14. Orígenes seleccionables y lugares publicados en el escenario de prueba. El identificador 99 se reserva para una referencia ausente. Todos los arcos de prueba son dirigidos. 20 une A y B con 12 m y escalones, 21 une B y D con 8 m y compatibilidad desconocida. 22 une A y C con 18 m y 23 une C y D con 16 m, ambos compatibles con STEP_FREE. No modificar la muestra real.

| Solicitud | Resultado requerido |
| --- | --- |
| A a lugar 2 | ROUTE_FOUND, 20 m por 20 y 21 |
| A a lugar 2 sin escalones | ROUTE_FOUND, 34 m por 22 y 23 |
| B a lugar 2 sin escalones | NO_ROUTE |
| D a lugar 2 | ALREADY_AT_DESTINATION, 0 m |
| A a lugar 3 | NO_ROUTE |
| Origen 99 o destino 99 | Dos casos con HTTP 422 e INVALID_ROUTE_SELECTION |

Configurar NAVI_V2_URL y NAVI_V3_URL con orígenes distintos, NAVI_CU02_COMPARE=1 y repetir verify sobre los entornos preparados con esos datos. Comparar estado HTTP, resultado de negocio, acceso, coste en milímetros, continuidad y secuencia de tramos. El cliente no siembra datos ni mide rendimientos. Registrar ambos SHA y las evidencias de autorización del conjunto. Queda pendiente validar los puertos oficiales, la independencia del dominio real y la equivalencia V2/V3 con ambas implementaciones disponibles.

## Resultados del 29 de diciembre de 2026

En la rama de pruebas se ejecutó `mvnw.cmd verify dependency:tree` con PostgreSQL/PostGIS y las bases aisladas de integración. Pasaron 94 de 95 pruebas. La única omitida fue `runSameScenariosAgainstBothDeployments`, que requiere los dos despliegues. Se ejecutaron ocho pruebas de Cu02ComparisonTest, entre ellas las siete entradas de la tabla con el lector en memoria y el de PostGIS. También pasaron las 187 pruebas de frontend, typecheck y build.

La prueba exige que el dominio rechace distancias cero, negativas y superiores al máximo de 999 999 999 999 mm antes de buscar la ruta. Los importes de 20 y 34 m pertenecen solo al ejemplo sintético. El control HTTP local utiliza respuestas simuladas. Las posiciones sintéticas no demuestran precisión cartográfica.

| Aspecto | Comprobado ahora | Pendiente en V3 |
| --- | --- | --- |
| Algoritmo | PedestrianRouter del repositorio sin modificaciones | Repetir con el núcleo publicado en NAVI-19 |
| Sustitución | Lectores de prueba con las mismas siete entradas | Adaptar la memoria al puerto acordado y ejecutar con el adaptador de NAVI-21 |
| Equivalencia | Acceso D, milímetros, restricciones, estado y tramos en el banco de prueba | Contrastar ambas versiones desplegadas y registrar los dos SHA |

Cuando se integre NAVI-18 hay que actualizar las importaciones del dominio en las pruebas al paquete modular acordado. Mantener el PR en borrador hasta disponer de los contratos y despliegues correspondientes.
