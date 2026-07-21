package cortex.agent.application.handler;

import cortex.agent.domain.IncomingMessage;

public interface MessageFilter {
    /** @return true to continue the chain, false to swallow the message */
    boolean apply(IncomingMessage msg);
}
