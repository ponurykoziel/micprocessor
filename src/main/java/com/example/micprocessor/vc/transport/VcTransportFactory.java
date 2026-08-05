package com.example.micprocessor.vc.transport;

import com.example.micprocessor.vc.client.VcClientConfig;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import org.jboss.logging.Logger;

/**
 * CDI factory that creates {@link VcTransport} instances based on configuration.
 * <p>
 * Reads the transport type from config (default: websocket). Uses
 * {@link VcClientConfig} for connection parameters (server host, protocol version,
 * nickname).
 * </p>
 * <p>
 * Auto-detects TLS: if {@code server-host} has an {@code https://} scheme,
 * the transport uses {@code wss://} and defaults to port 443. If {@code http://},
 * uses {@code ws://} and defaults to port 80. No scheme → backward-compatible
 * (port 8080, {@code ws://}).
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
        String host = clientConfig.getEffectiveHost();
        boolean tls = clientConfig.isTls();
        int port = resolvePort(tls);

        LOG.infof("VC transport factory: type=%s, host=%s, port=%d, tls=%s",
                transportType, host, port, tls);

        return switch (transportType) {
            case "websocket" -> new WebSocketVcTransport(host, port, tls);
            default -> throw new IllegalArgumentException(
                    "Unknown VC transport type: " + transportType
                    + " (supported: websocket)");
        };
    }

    /**
     * Resolve the effective port.
     * <p>
     * If the user explicitly set a non-default port, use it. Otherwise,
     * auto-detect based on TLS: 443 for https, 80 for http, 8080 for no scheme.
     * </p>
     */
    private int resolvePort(boolean tls) {
        if (clientConfig.hasScheme()) {
            // User provided a scheme — if port is still the default 8080, auto-detect
            if (serverPort == 8080) {
                return tls ? 443 : 80;
            }
        }
        return serverPort;
    }
}
