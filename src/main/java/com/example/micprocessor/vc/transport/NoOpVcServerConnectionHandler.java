package com.example.micprocessor.vc.transport;

import org.jboss.logging.Logger;

/**
 * Default no-op implementation of {@link VcServerConnectionHandler}.
 * <p>
 * Not a CDI bean — {@link com.example.micprocessor.vc.server.VcServer} is the
 * sole CDI implementation of {@link VcServerConnectionHandler} and handles
 * the disabled case internally (checks {@code micprocessor.vc.enabled} in
 * {@code onConnect()} and closes the transport if VC is off).
 * </p>
 * <p>
 * This class is retained as a simple default/fallback for non-CDI usage
 * (e.g. tests, standalone embedding).
 * </p>
 */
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