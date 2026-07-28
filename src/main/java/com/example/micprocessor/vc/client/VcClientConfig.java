package com.example.micprocessor.vc.client;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;

/**
 * Voice chat client configuration — settings for connecting to a remote VC server.
 * <p>
 * Bound to properties under {@code micprocessor.vc.client.*}.
 * </p>
 */
@ApplicationScoped
public class VcClientConfig {

    @ConfigProperty(name = "micprocessor.vc.client.server-host", defaultValue = "localhost")
    String serverHost;

    @ConfigProperty(name = "micprocessor.vc.client.protocol-version", defaultValue = "1")
    int protocolVersion;

    @ConfigProperty(name = "micprocessor.vc.client.nickname", defaultValue = "anonymous")
    String nickname;

    @ConfigProperty(name = "micprocessor.vc.client.default-room", defaultValue = "")
    String defaultRoom;

    public String getServerHost() {
        return serverHost;
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }

    public String getNickname() {
        return nickname;
    }

    public String getDefaultRoom() {
        return defaultRoom;
    }
}