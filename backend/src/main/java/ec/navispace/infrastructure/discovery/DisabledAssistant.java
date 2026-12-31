package ec.navispace.infrastructure.discovery;

import ec.navispace.application.discovery.AssistantFailure;
import ec.navispace.application.discovery.AssistantPort;
import ec.navispace.application.discovery.AssistantProposal;

/**
 * Assistant used while no AI provider is configured. It never calls anything: every request is
 * answered as unavailable, so CU08 continues with conventional search (RN-F03-05). It keeps the
 * application working without a key, a network or an account.
 */
public final class DisabledAssistant implements AssistantPort {
    @Override
    public AssistantProposal propose(String need) {
        throw new AssistantFailure(AssistantFailure.Reason.UNAVAILABLE);
    }
}
