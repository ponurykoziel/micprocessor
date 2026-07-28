package com.example.micprocessor.vc.transport;

import jakarta.enterprise.context.ApplicationScoped;

import org.jboss.logging.Logger;

/**
 * Default no-op implementation of {@link VcServerConnectionHandler}.
 * <p>
 * Active when voice chat is disabled ({@code micprocessor.vc.enabled=false}).
 * When VC is enabled, the {@link com.example.micprocessor.vc.server.VcServer}
 * bean takes precedence as the implementation.
 * </p>
 */
@ApplicationScoped
public class NoOpVcServerConnectionHandler implements VcServerConnectionHandler {

    private static final Logger LOG = Logger.getLogger(NoOpVcServerConnectionHandler.class);

    @Override
    public void onConnect(VcServerTransport transport) {
        LOG.debug("VC connection received but VC is disabled — closing");
        transport.close();
    }

    @Override
    public void onDisconnect(VcServerTransport transport) {
        // no-op
    }
}