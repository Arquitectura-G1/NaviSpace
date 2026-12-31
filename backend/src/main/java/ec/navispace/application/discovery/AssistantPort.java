package ec.navispace.application.discovery;

/**
 * Output port of CU08. The core of Discovery owns this interface and its data. An adapter for an
 * external AI provider implements it and translates everything it receives into these types, so
 * no provider type, error or credential ever reaches the core (DDD-035, anti-corruption layer).
 *
 * <p>The assistant only proposes. It has no authority over the catalog: the use case checks every
 * proposed destination against the published catalog before showing it (RN-F03-02, RN-F03-05).
 */
public interface AssistantPort {
    /**
     * Interprets a need written in natural language.
     *
     * @throws AssistantFailure when the assistant is unavailable, too slow or answers with
     *     something that cannot be used. Implementations must not throw anything else.
     */
    AssistantProposal propose(String need);
}
