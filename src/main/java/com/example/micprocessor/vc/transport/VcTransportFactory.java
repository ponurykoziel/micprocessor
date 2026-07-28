package com.example.micprocessor.vc.transport;

import com.example.micprocessor.vc.client.VcClientConfig;
import com.example.micprocessor.vc.client.VcClientSetup;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import org.jboss.logging.Logger;

/**
 * CDI factory that creates {@link VcTransport} instances based on configuration.
 * <p>
 * Reads the transport type from config (default: websocket). Uses
 * {@link VcClientSetup} for connection parameters (server host, protocol version,
 * nickname).
 * </p>
 */
@ApplicationScoped
public class VcTransportFactory {

    private static final Logger LOG = Logger.getLogger(VcTransportFactory.class);

    @Inject
    VcClientConfig clientConfig;

    @ConfigProperty(name = "micprocessor.vc.client.transport-type", defaultValue = "websocket")
    String transportType;

    @ConfigProperty(name = "micprocessor.vc.client.server-port", defaultValue = "8080")
    int serverPort;

    /**
     * Produce a {@link VcTransport} instance based on the configured transport type.
     *
     * @return a new transport instance
     */
    @Produces
    @ApplicationScoped
    public VcTransport produceTransport() {
        LOG.infof("VC transport factory: type=%s, host=%s, port=%d",
                transportType, clientConfig.getServerHost(), serverPort);

        return switch (transportType) {
            case "websocket" -> new WebSocketVcTransport(
                    clientConfig.getServerHost(), serverPort);
            default -> throw new IllegalArgumentException(
                    "Unknown VC transport type: " + transportType
                    + " (supported: websocket)");
        };
    }
}