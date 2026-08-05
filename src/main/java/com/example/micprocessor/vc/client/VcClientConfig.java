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

    /**
     * @return true if the server-host value includes a scheme (http:// or https://)
     */
    public boolean hasScheme() {
        return serverHost != null && (serverHost.startsWith("http://") || serverHost.startsWith("https://"));
    }

    /**
     * @return true if the server-host value uses the https:// scheme
     */
    public boolean isTls() {
        return serverHost != null && serverHost.startsWith("https://");
    }

    /**
     * Return the hostname portion of server-host, stripping any scheme prefix.
     * <p>
     * Examples:
     * <ul>
     *   <li>{@code localhost} → {@code localhost}</li>
     *   <li>{@code https://vcserver.sheahorn.com} → {@code vcserver.sheahorn.com}</li>
     *   <li>{@code http://10.0.0.5} → {@code 10.0.0.5}</li>
     * </ul>
     * </p>
     *
     * @return the host without scheme
     */
    public String getEffectiveHost() {
        if (serverHost == null) return "localhost";
        if (serverHost.startsWith("https://")) return serverHost.substring(8);
        if (serverHost.startsWith("http://")) return serverHost.substring(7);
        return serverHost;
    }
}
