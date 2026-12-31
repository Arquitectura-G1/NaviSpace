package ec.navispace.infrastructure.discovery;

/**
 * Boundary with an external AI provider, inside the infrastructure layer only. A client talks to the
 * provider (HTTP, SDK, credentials) and returns what it got as a {@link ProviderAnswer}. It knows
 * nothing about the core: the external assistant adapter turns this into the core's own types.
 *
 * <p>Sending is limited to the visitor's need, already validated and at most 200 characters. A
 * client must never add secrets, personal data or anything else to what it sends.
 */
public interface AssistantClient {
    /**
     * @throws ProviderException when the provider cannot be reached, does not answer in time or
     *     refuses the call. Implementations must not let provider exceptions escape.
     */
    ProviderAnswer ask(String need);
}
