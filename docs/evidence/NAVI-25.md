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

El siguiente diagrama ilustra la regla que se ensayará en V2. Los nombres A y B son ejemplos de prueba. El equipo debe confirmar módulos y paquetes expuestos.

```mermaid
flowchart LR
  subgraph A[Módulo A]
    IA[Implementación de A] --> PA[Contrato de A]
  end
  subgraph B[Módulo B]
    PB[Contrato de B]
    IB[Implementación de B] --> PB
  end
  IA --> PB
  IA -. acceso prohibido .-> IB
```

## Ejecución

La primera ejecución de CI falló en Docker por falta de ../docs/api/openapi.yaml. Compose proporciona docs/api como contexto de compilación adicional. Solo se copia el contrato a la etapa de pruebas, sin incluirlo en la imagen de ejecución. Si se construye el backend directamente desde la raíz usar `docker build --build-context contract=docs/api backend`.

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
