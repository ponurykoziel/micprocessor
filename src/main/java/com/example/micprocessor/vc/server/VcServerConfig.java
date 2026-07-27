package com.example.micprocessor.vc.server;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;

/**
 * Voice chat server configuration — settings for hosting a VC server.
 * <p>
 * Bound to properties under {@code micprocessor.vc.server.*}.
 * </p>
 */
@ApplicationScoped
public class VcServerConfig {

    @ConfigProperty(name = "micprocessor.vc.server.port", defaultValue = "5060")
    int port;

    @ConfigProperty(name = "micprocessor.vc.server.max-clients", defaultValue = "32")
    int maxClients;

    @ConfigProperty(name = "micprocessor.vc.server.protocol-version", defaultValue = "1")
    int protocolVersion;

    public int getPort() {
        return port;
    }

    public int getMaxClients() {
        return maxClients;
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }
}