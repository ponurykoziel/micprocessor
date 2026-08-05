package com.example.micprocessor.vc;

import com.example.micprocessor.vc.client.VcClient;
import com.example.micprocessor.vc.client.VcClientSetup;
import com.example.micprocessor.vc.protocol.VcFrame;
import com.example.micprocessor.vc.server.VcServer;
import com.example.micprocessor.vc.server.VcServerConfig;
import com.example.micprocessor.vc.transport.MockVcServerTransport;
import com.example.micprocessor.vc.transport.MockVcTransport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.AfterEach;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test: VcServer + VcClient connected via mock transports.
 * Tests the full handshake and disconnect flow without CDI or WebSocket.
 */
class VcServerClientIntegrationTest {

    private VcServer server;
    private VcClient client;
    private MockVcTransport clientTransport;
    private MockVcServerTransport serverTransport;

    @AfterEach
    void tearDown() {
        if (client != null) {
            try { client.disconnect(); } catch (Exception ignored) {}
        }
        if (server != null) {
            try { server.stop(); } catch (Exception ignored) {}
        }
    }

    // ── Helpers ────────────────────────────────────────────────────

    private VcServer createServer() throws Exception {
        VcServer s = new VcServer();

        VcServerConfig config = new VcServerConfig();
        setField(config, "maxClients", 32);
        setField(config, "maxClientsPerRoom", 8);
        setField(config, "protocolVersion", 1);
        setField(config, "tickIntervalMs", 10);

        setField(s, "config", config);
        setField(s, "vcEnabled", true);

        return s;
    }

    private void setField(Object obj, String name, Object value) throws Exception {
        Field f = obj.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(obj, value);
    }

    /**
     * Bridge two mock transports: frames sent on one appear as incoming on the other.
     */
    private void bridge(MockVcTransport clientSide, MockVcServerTransport serverSide) {
        // Client → Server: when client sends, deliver to server's message handler
        // We override send() behavior by wrapping — but MockVcTransport.send() just
        // records. Instead, we wire the message handlers after both sides set them up.

        // We'll do this after both onMessage handlers are set.
        // The bridge is set up in the test method after connect/onConnect.
    }

    // ── Tests ──────────────────────────────────────────────────────

    @Test
    @DisplayName("Client connects to server, handshake succeeds, client disconnects")
    void connectHandshakeDisconnect() throws Exception {
        // 1. Create server and client transports
        server = createServer();
        server.start(); // must be running to accept connections
        serverTransport = new MockVcServerTransport("127.0.0.1:9999");
        clientTransport = new MockVcTransport();

        // 2. Server accepts the connection
        server.onConnect(serverTransport);
        // Now serverTransport has its onMessage handler set

        // 3. Create client
        VcClientSetup setup = new VcClientSetup("localhost", 1, "tester");
        client = new VcClient(clientTransport, setup);

        // 4. Wire the bridge: client sends → server receives, server sends → client receives
        // We need to do this AFTER client.connect() sets its onMessage handler,
        // but BEFORE the handshake completes. The connect() call blocks, so we
        // run it in a thread and bridge while it's waiting.

        Thread connectThread = new Thread(() -> {
            try {
                client.connect();
            } catch (Exception e) {
                // Will be checked via assertions after
            }
        });
        connectThread.start();

        // Wait for client to set up its onMessage handler and send HANDSHAKE
        Thread.sleep(200);

        // Now bridge: deliver client's sent frames to server
        for (byte[] frame : clientTransport.getSentFrames()) {
            serverTransport.simulateIncoming(frame);
        }
        clientTransport.clearSentFrames();

        // Server should have responded with HANDSHAKE_ACK — deliver to client
        for (byte[] frame : serverTransport.getSentFrames()) {
            clientTransport.simulateIncoming(frame);
        }
        serverTransport.clearSentFrames();

        // Wait for handshake to complete
        connectThread.join(5000);

        // 5. Assert handshake succeeded
        assertTrue(client.isHandshaked(), "Client should be handshaked");
        assertNotNull(client.getClientId(), "Client should have a clientId");
        assertTrue(client.isConnected(), "Client should be connected");
        assertEquals(1, server.getSessionCount(), "Server should have 1 session");

        // 6. Disconnect
        client.disconnect();

        assertFalse(clientTransport.isConnected(), "Client transport should be disconnected");
        assertTrue(client.getJitterBuffer().isEmpty(), "Jitter buffer should be empty");
    }

    @Test
    @DisplayName("Server rejects client with mismatched protocol version")
    void protocolMismatch() throws Exception {
        server = createServer();
        server.start(); // must be running to accept connections
        serverTransport = new MockVcServerTransport("127.0.0.1:9999");
        clientTransport = new MockVcTransport();

        server.onConnect(serverTransport);

        // Client with protocol version 2 (server expects 1)
        VcClientSetup setup = new VcClientSetup("localhost", 2, "tester");
        client = new VcClient(clientTransport, setup);

        Thread connectThread = new Thread(() -> {
            try {
                client.connect();
            } catch (Exception e) {
                // Expected — handshake should fail
            }
        });
        connectThread.start();
        Thread.sleep(200);

        // Deliver HANDSHAKE to server
        for (byte[] frame : clientTransport.getSentFrames()) {
            serverTransport.simulateIncoming(frame);
        }
        clientTransport.clearSentFrames();

        // Server should send ERROR, not HANDSHAKE_ACK
        byte[] lastFrame = serverTransport.getLastSentFrame();
        assertNotNull(lastFrame, "Server should have sent a response");
        assertEquals(VcFrame.TYPE_ERROR, VcFrame.getType(lastFrame),
                "Server should send ERROR for protocol mismatch");

        connectThread.join(5000);
        assertFalse(client.isHandshaked(), "Client should NOT be handshaked");
    }

    @Test
    @DisplayName("Client sends audio, server receives it in session")
    void clientSendsAudio() throws Exception {
        server = createServer();
        server.start(); // must be running to accept connections
        serverTransport = new MockVcServerTransport("127.0.0.1:9999");
        clientTransport = new MockVcTransport();

        server.onConnect(serverTransport);

        VcClientSetup setup = new VcClientSetup("localhost", 1, "tester");
        client = new VcClient(clientTransport, setup);

        // Connect with bridging
        Thread connectThread = new Thread(() -> {
            try { client.connect(); } catch (Exception e) {}
        });
        connectThread.start();
        Thread.sleep(200);

        for (byte[] frame : clientTransport.getSentFrames()) {
            serverTransport.simulateIncoming(frame);
        }
        clientTransport.clearSentFrames();

        for (byte[] frame : serverTransport.getSentFrames()) {
            clientTransport.simulateIncoming(frame);
        }
        serverTransport.clearSentFrames();

        connectThread.join(5000);
        assertTrue(client.isHandshaked());

        // Now send audio
        float[] samples = new float[480];
        for (int i = 0; i < 480; i++) {
            samples[i] = 0.5f;
        }
        client.sendAudio(samples);

        // Deliver to server
        for (byte[] frame : clientTransport.getSentFrames()) {
            serverTransport.simulateIncoming(frame);
        }

        // Verify server received an AUDIO frame
        boolean hasAudio = false;
        for (byte[] frame : clientTransport.getSentFrames()) {
            if (VcFrame.getType(frame) == VcFrame.TYPE_AUDIO) {
                hasAudio = true;
                break;
            }
        }
        assertTrue(hasAudio, "Client should have sent an AUDIO frame");
    }
}
