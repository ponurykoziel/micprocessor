package com.example.micprocessor.vc.client;

/**
 * Voice chat client setup — the parameters a user configures to connect
 * to a remote VC server.
 * <p>
 * This is a simple POJO domain object. It can be serialized to JSON for
 * API responses and UI forms.
 * </p>
 */
public class VcClientSetup {

    private String serverHost;
    private int protocolVersion;
    private String nickname;

    public VcClientSetup() {
    }

    public VcClientSetup(String serverHost, int protocolVersion, String nickname) {
        this.serverHost = serverHost;
        this.protocolVersion = protocolVersion;
        this.nickname = nickname;
    }

    public String getServerHost() {
        return serverHost;
    }

    public void setServerHost(String serverHost) {
        this.serverHost = serverHost;
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }

    public void setProtocolVersion(int protocolVersion) {
        this.protocolVersion = protocolVersion;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    @Override
    public String toString() {
        return "VcClientSetup{serverHost='" + serverHost + "', protocolVersion=" + protocolVersion
                + ", nickname='" + nickname + "'}";
    }
}