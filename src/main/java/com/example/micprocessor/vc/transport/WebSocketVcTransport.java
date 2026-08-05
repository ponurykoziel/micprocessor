package com.example.micprocessor.vc.transport;

import org.jboss.logging.Logger;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Client-side WebSocket transport for voice chat.
 * <p>
 * Wraps {@link java.net.http.WebSocket} (Java native, available since Java 11,
 * no extra dependency). The project targets Java 17.
 * </p>
 */
public class WebSocketVcTransport implements VcTransport {

    private static final Logger LOG = Logger.getLogger(WebSocketVcTransport.class);

    private final String serverHost;
    private final int serverPort;
    private final boolean tls;

    private HttpClient httpClient;
    private WebSocket webSocket;
    private volatile boolean connected = false;

    private Consumer<byte[]> messageHandler;
    private final CountDownLatch closeLatch = new CountDownLatch(1);

    /**
     * @param serverHost remote server host (no scheme)
     * @param serverPort remote server port
     * @param tls        if true, use {@code wss://}; if false, use {@code ws://}
     */
    public WebSocketVcTransport(String serverHost, int serverPort, boolean tls) {
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.tls = tls;
    }

    @Override
    public void connect() throws Exception {
        String scheme = tls ? "wss" : "ws";
        String uri = String.format("%s://%s:%d/ws/vc", scheme, serverHost, serverPort);
        LOG.infof("VC client connecting to %s", uri);

        httpClient = HttpClient.newHttpClient();
        CompletableFuture<WebSocket> future = httpClient.newWebSocketBuilder()
                .buildAsync(URI.create(uri), new VcWebSocketListener());

        webSocket = future.get(10, TimeUnit.SECONDS);
        connected = true;
        LOG.info("VC client WebSocket connected");
    }

    @Override
    public void disconnect() {
        connected = false;
        if (webSocket != null) {
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "client disconnect");
        }
        // HttpClient in Java 17 has no close() method — it becomes closeable in Java 21.
        // The client's resources (thread pool) will be cleaned up by GC.
        httpClient = null;
        LOG.info("VC client disconnected");
    }

    @Override
    public void send(byte[] data) {
        if (webSocket != null && connected) {
            webSocket.sendBinary(ByteBuffer.wrap(data), true);
        }
    }

    @Override
    public void onMessage(Consumer<byte[]> handler) {
        this.messageHandler = handler;
    }

    @Override
    public boolean isConnected() {
        return connected;
    }

    // ── WebSocket listener ─────────────────────────────────────────

    private class VcWebSocketListener implements WebSocket.Listener {

        private ByteBuffer accumulated = ByteBuffer.allocate(0);

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(Long.MAX_VALUE);
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
            // Append incoming data
            ByteBuffer combined = ByteBuffer.allocate(accumulated.remaining() + data.remaining());
            combined.put(accumulated);
            combined.put(data);
            combined.flip();
            accumulated = combined;

            if (last) {
                byte[] bytes = new byte[accumulated.remaining()];
                accumulated.get(bytes);
                accumulated = ByteBuffer.allocate(0);

                if (messageHandler != null) {
                    messageHandler.accept(bytes);
                }
            }

            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            connected = false;
            closeLatch.countDown();
            LOG.infof("VC client WebSocket closed: %d %s", statusCode, reason);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            connected = false;
            closeLatch.countDown();
            LOG.errorf(error, "VC client WebSocket error");
        }
    }
}
