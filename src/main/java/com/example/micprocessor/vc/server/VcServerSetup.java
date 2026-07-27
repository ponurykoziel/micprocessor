package com.example.micprocessor.vc.server;

/**
 * Voice chat server setup — the parameters for hosting a VC server.
 * <p>
 * This is a simple POJO domain object. It can be serialized to JSON for
 * API responses and UI forms.
 * </p>
 */
public class VcServerSetup {

    private int port;
    private int maxClients;
    private int protocolVersion;

    public VcServerSetup() {
    }

    public VcServerSetup(int port, int maxClients, int protocolVersion) {
        this.port = port;
        this.maxClients = maxClients;
        this.protocolVersion = protocolVersion;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public int getMaxClients() {
        return maxClients;
    }

    public void setMaxClients(int maxClients) {
        this.maxClients = maxClients;
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }

    public void setProtocolVersion(int protocolVersion) {
        this.protocolVersion = protocolVersion;
    }

    @Override
    public String toString() {
        return "VcServerSetup{port=" + port + ", maxClients=" + maxClients
                + ", protocolVersion=" + protocolVersion + "}";
    }
}