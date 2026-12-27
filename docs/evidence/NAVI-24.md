# NAVI-24 · Comparación de CU02

Las clases de backend/src/test/java/ec/navispace/cu02 pertenecen al banco de pruebas. El código de producción de develop 7d0be5b aún no contiene el puerto de navegación del equipo. NetworkReader y RouteProbe son interfaces locales de prueba, pendientes de adaptación al contrato interno oficial. La implementación HTTP consume POST /api/v1/public/spaces/{spaceId}/routes/calculate del OpenAPI vigente en el repositorio.

## Reproducción y alcance

Ejecutar `./mvnw verify` desde backend. El adaptador en memoria conserva una instantánea inmutable por espacio y lugar. El lector alternativo invierte el orden de las aristas. El cálculo de referencia en Java usa Dijkstra, costes enteros y desempate según la exportación de Arquitectura V1, sección 22.9. ArchUnit comprueba que la referencia no dependa del adaptador concreto, HTTP, JDBC, Spring ni Jackson. Una prueba HTTP local contrasta los siete casos con respuestas sintéticas reducidas a los campos comparados.

```mermaid
flowchart LR
  C[Casos CU02] --> P[RouteProbe]
  R[Referencia Java] -. implementa .-> P
  H[Cliente HTTP] -. implementa .-> P
  R --> L[NetworkReader]
  M[Memoria] -. implementa .-> L
  O[Orden inverso] -. implementa .-> L
  H --> V[Entorno V2 o V3]
```

## Datos sintéticos comunes

La [historia HU-V3-04](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/7077892) v3 designa el puerto LeerRedPublicada. NAVI-21 define su firma y la instantánea. Este ensayo se limita al contrato local de pruebas hasta que se integre ese puerto.

Con NAVI_TEST_JDBC_URL y NAVI_TEST_DB_PASSWORD configurados para el rol de ejecución de una instancia PostGIS aislada, repite `./mvnw verify`. PostgisFixtureNetwork usa JdbcClient y una sola consulta sin escrituras. Reconstruye la red sintética mediante coordenadas planas en metros y calcula longitudes con ST_Length. El acceso desconectado permanece en la red aunque carezca de arcos. La misma referencia ejecuta los siete casos con ambos lectores. Una excepción del lector se propaga y se distingue de NO_ROUTE.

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
| Origen 99 o destino 99 | Dos casos con HTTP 422 |

Configurar NAVI_V2_URL y NAVI_V3_URL con orígenes distintos, NAVI_CU02_COMPARE=1 y repetir verify sobre los entornos preparados con esos datos. Comparar estado HTTP, resultado de negocio, acceso, coste en milímetros, continuidad y secuencia de tramos. El cliente no siembra datos ni mide rendimientos. Registrar ambos SHA y las evidencias de autorización del conjunto. Queda pendiente validar los puertos oficiales, la independencia del dominio real y la equivalencia V2/V3 con ambas implementaciones disponibles.
