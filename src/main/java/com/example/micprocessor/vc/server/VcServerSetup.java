package com.example.micprocessor.vc.server;

/**
 * Voice chat server setup — the parameters for hosting a VC server.
 * <p>
 * This is a simple POJO domain object. It can be serialized to JSON for
 * API responses and UI forms.
 * </p>
 * <p>
 * No port field — WebSocket runs on the main Quarkus HTTP port.
 * </p>
 */
public class VcServerSetup {

    private int maxClients;
    private int maxClientsPerRoom;
    private int protocolVersion;

    public VcServerSetup() {
    }

    public VcServerSetup(int maxClients, int maxClientsPerRoom, int protocolVersion) {
        this.maxClients = maxClients;
        this.maxClientsPerRoom = maxClientsPerRoom;
        this.protocolVersion = protocolVersion;
    }

    public int getMaxClients() {
        return maxClients;
    }

    public void setMaxClients(int maxClients) {
        this.maxClients = maxClients;
    }

    public int getMaxClientsPerRoom() {
        return maxClientsPerRoom;
    }

    public void setMaxClientsPerRoom(int maxClientsPerRoom) {
        this.maxClientsPerRoom = maxClientsPerRoom;
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }

    public void setProtocolVersion(int protocolVersion) {
        this.protocolVersion = protocolVersion;
    }

    @Override
    public String toString() {
        return "VcServerSetup{maxClients=" + maxClients
                + ", maxClientsPerRoom=" + maxClientsPerRoom
                + ", protocolVersion=" + protocolVersion + "}";
    }
}