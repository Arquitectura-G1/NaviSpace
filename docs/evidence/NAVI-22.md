# NAVI-22 · Isolating the AI assistant and the search in Discovery (BC03)

[HU-V3-03](https://navispace-atlassian-net.atlassian.net/browse/NAVI-22) · BC03 · CU07 and CU08 · December 31, 2026

## What changed

The external AI provider now sits behind an output port owned by the core of Discovery. The core knows nothing about providers, HTTP, Spring or logging. If the assistant fails, CU07 keeps searching the published catalog and CU02 is not affected.

The [OpenAPI](../api/openapi.yaml) already defined `POST /public/spaces/{spaceId}/recommendations` (CU08, `RecommendationResult`), but the backend did not implement it. This task builds the use case, its ports and its adapters. It does not add the HTTP controller and does not modify the OpenAPI.

| Piece | Layer | Role |
| --- | --- | --- |
| `AssistantPort`, `AssistantProposal`, `AssistantFailure` | `application.discovery` | Output port of the core. The assistant only proposes terms and destinations. The only possible failure is `AssistantFailure`, with a fixed message |
| `RecommendationMode`, `FallbackReason`, `Recommendation`, `RecommendationRequest` | `application.discovery` | CU08 model with the same rules as the OpenAPI (`AI_ASSISTED` has no reason, `CONVENTIONAL` always has one, at most 20 items, query of 1 to 200 characters) |
| `RecommendCatalog` | `application.discovery` | CU08 use case. The published catalog is the only authority. If the AI fails, it answers with the conventional search of CU07 |
| `DisabledAssistant` | `infrastructure.discovery` | "No AI" adapter, the default. Always answers "unavailable" |
| `AssistantClient`, `ProviderAnswer`, `ProviderException` | `infrastructure.discovery` | Boundary with the provider. The answer is kept untrusted |
| `ExternalAssistant` | `infrastructure.discovery` | Anti-corruption layer (DDD-035). Translates the answer into core types, drops what is invalid and maps errors to `AssistantFailure` |
| `DiscoveryConfiguration` | `bootstrap` | The only place that assembles the assistant and the use case |

## Dependency diagram

Arrows point toward the core. Adapters depend on the core, never the other way round. Navigation has no arrow toward Discovery.

```mermaid
flowchart LR
  subgraph Core[Discovery core]
    RC[RecommendCatalog · CU08]
    PD[PublicDiscovery · CU07]
    AP[(AssistantPort)]
    RC --> AP
    RC --> PD
  end
  subgraph Adapters[Adapters · infrastructure.discovery]
    DA[DisabledAssistant]
    EA[ExternalAssistant · anti-corruption]
    AC[(AssistantClient)]
    EA --> AC
  end
  DA -. implements .-> AP
  EA -. implements .-> AP
  CL[Provider client · pending] -. implements .-> AC
  B[bootstrap · assembly] --> RC
  B --> DA
  NAV[Navigation · CU02] -. no dependency .- Core
```

## Acceptance criteria

| Ticket criterion | Evidence |
| --- | --- |
| The external AI client implements an output port of the core without leaking provider types | `ExternalAssistantTest` (translation and discarding), `ProviderLeakageTest`, rule `providerTypesNeverLeaveTheAdapters` of `AssistantBoundaryTest` |
| With the AI disconnected or failing, CU07 keeps working and CU02 runs normally | `AssistantFailureDoesNotAffectSearchTest` (6 kinds of failure, CU07 never calls the provider, an outage does not stick), `DisabledAssistantTest`, `NavigationIndependenceTest` |
| No Discovery adapter depends on the Navigation core outside its public ports | Rule `discoveryReachesNavigationOnlyThroughItsApi` of `NavigationIndependenceTest` |
| The AI cannot add destinations that do not exist (RN-F03-05, FA02) | `AssistantInventionsTest` and `AssistantFailureDoesNotAffectSearchTest` (invented ids, ids of another space and place ids are discarded) |
| Provider data does not reach the visitor or the logs | `ProviderLeakageTest`, `ExternalAssistantFailuresTest` |

## Local run

Java 25 and the Maven Wrapper were used from `backend`.

| Directory | Command | Result |
| --- | --- | --- |
| `backend` | `.\mvnw.cmd verify` | Tests run: 196, Failures: 0, Errors: 0, Skipped: 34 (they need PostGIS and run in the CI Docker job) |

New tests in this task: 82 (114 before starting). By class: `AssistantPortTest` 5, `RecommendationModeTest` 4, `RecommendationTest` 4, `RecommendationRequestTest` 4, `RecommendCatalogTest` 8, `AssistantInventionsTest` 6, `AssistantMisbehaviorTest` 4, `RecommendationOrderingTest` 5, `DisabledAssistantTest` 2, `ProviderBoundaryTest` 5, `ExternalAssistantTest` 8, `ExternalAssistantFailuresTest` 5, `DiscoveryConfigurationTest` 3, `AssistantFailureDoesNotAffectSearchTest` 6, `ProviderLeakageTest` 5, plus the rules of `AssistantBoundaryTest` (5) and `NavigationIndependenceTest` (3).

## Decisions and limits

- **Provider.** Not chosen yet. Gemini is the provisional proposal, subject to the team's decision. There is no real client, key or account. Until then the application starts with `DisabledAssistant`, and CU08 always answers in `CONVENTIONAL` mode with reason `AI_UNAVAILABLE`. Once a provider is chosen, a class implementing `AssistantClient` is added and a single bean in `DiscoveryConfiguration` is changed. The provider's API format must be checked against its official documentation and tested with a real key. The key goes in an environment variable or in `.secrets/`, never in Git.
- **No HTTP endpoint.** The CU08 controller is left for another task. The `RecommendCatalog` use case has no consumers yet.
- **Unexpected adapter errors.** `RecommendCatalog` catches `RuntimeException` from the port and answers with conventional search on purpose: a broken adapter must not leave the visitor without an answer. Adapters log the error (its type only, without message or stack trace). JVM `Error`s are not caught.
- **Privacy.** Only the already validated query text (1 to 200 characters) would be sent to the provider. The space, the catalog and personal data are never sent.
- **Scope.** `docs/api/openapi.yaml`, `pom.xml`, `ci.yaml`, migrations and the frontend are unchanged.
