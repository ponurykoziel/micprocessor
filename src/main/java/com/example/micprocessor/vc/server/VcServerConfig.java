package com.example.micprocessor.vc.server;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;

/**
 * Voice chat server configuration — settings for hosting a VC server.
 * <p>
 * Bound to properties under {@code micprocessor.vc.server.*}.
 * No port field — WebSocket runs on the main Quarkus HTTP port.
 * </p>
 */
@ApplicationScoped
public class VcServerConfig {

    @ConfigProperty(name = "micprocessor.vc.server.max-clients", defaultValue = "32")
    int maxClients;

    @ConfigProperty(name = "micprocessor.vc.server.max-clients-per-room", defaultValue = "8")
    int maxClientsPerRoom;

    @ConfigProperty(name = "micprocessor.vc.server.protocol-version", defaultValue = "1")
    int protocolVersion;

    /** Tick interval in milliseconds. Frame size = tickIntervalMs × 48 samples. */
    @ConfigProperty(name = "micprocessor.vc.server.tick-interval-ms", defaultValue = "50")
    int tickIntervalMs;

    /** Playout buffer capacity in frames. */
    @ConfigProperty(name = "micprocessor.vc.server.playout-capacity", defaultValue = "100")
    int playoutCapacity;

    /** Playout buffer predelay in frames. Frames are withheld until this many arrive. */
    @ConfigProperty(name = "micprocessor.vc.server.playout-predelay-frames", defaultValue = "10")
    int playoutPredelayFrames;

    public int getMaxClients() {
        return maxClients;
    }

    public int getMaxClientsPerRoom() {
        return maxClientsPerRoom;
    }

    public int getProtocolVersion() {
        return protocolVersion;
    }

    public int getTickIntervalMs() {
        return tickIntervalMs;
    }

    /** Frame size in samples: tickIntervalMs × 48 (48 kHz). */
    public int getFrameSamples() {
        return tickIntervalMs * 48;
    }

    public int getPlayoutCapacity() {
        return playoutCapacity;
    }

    public int getPlayoutPredelayFrames() {
        return playoutPredelayFrames;
    }
}
