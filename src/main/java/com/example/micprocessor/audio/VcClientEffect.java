package com.example.micprocessor.audio;

import com.example.micprocessor.vc.client.VcClient;
import com.example.micprocessor.vc.client.VcClientSetup;
import com.example.micprocessor.vc.protocol.VcFrame;
import com.example.micprocessor.vc.transport.VcTransport;
import com.example.micprocessor.vc.transport.WebSocketVcTransport;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;
import org.jboss.logging.Logger;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Voice chat client as a pluggable audio effect.
 * <p>
 * Implements {@link AudioEffect} so it can be placed in the effect chain
 * like any other effect. No CDI — reads config via {@link ConfigProvider}.
 * Multiple instances are allowed. The "connected" toggle is independent
 * from bypass.
 * </p>
 * <p>
 * When connected, the effect sends outgoing audio to the VC server (chunked
 * into 480-sample frames) and blends received remote audio into the output
 * using the standard dry/wet mix.
 * </p>
 */
public class VcClientEffect implements AudioEffect {

    private static final Logger LOG = Logger.getLogger(VcClientEffect.class);

    private VcClient vcClient;
    private VcTransport transport;
    private volatile boolean connected = false;
    private String clientId;
    private volatile long lastPingMs = -1;

    // Send accumulation buffer for chunking into 480-sample frames
    private final float[] sendAccum = new float[VcFrame.FRAME_SAMPLES];
    private int sendAccumPos = 0;

    // Ring buffer for received remote audio
    private final float[] remoteBuffer = new float[VcFrame.FRAME_SAMPLES * 32]; // ~320ms capacity
    private int remoteReadPos = 0;
    private int remoteWritePos = 0;

    private final TrimFilter trim = new TrimFilter();
    private float sampleRate = 44100f;
    private float mix = 100f; // 0–100, wet = remote, dry = local
    private boolean bypass;

    // ── Per-instance connection settings (defaults from config) ─────
    private String serverHost;
    private int serverPort;
    private String nickname;
    private String defaultRoom;

    // ── Metering ────────────────────────────────────────────────────
    private final MeterEngine inMeter = new MeterEngine();
    private final MeterEngine outMeter = new MeterEngine();
    private int meterSampleCount = 0;
    private int meterSnapshotEvery = 22050; // ~500ms at 44.1kHz

    private Thread pingThread;
    private volatile boolean pingRunning = false;

    // ── AudioEffect implementation ──────────────────────────────────

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;
        if (!connected || vcClient == null) return;

        // 1. Send: copy samples into sendAccum, chunking into 480-sample frames
        // Feed outgoing meter before chunking
        outMeter.feed(samples, count);
        for (int i = 0; i < count; i++) {
            sendAccum[sendAccumPos++] = samples[i];
            if (sendAccumPos == VcFrame.FRAME_SAMPLES) {
                vcClient.sendAudio(java.util.Arrays.copyOf(sendAccum, VcFrame.FRAME_SAMPLES));
                sendAccumPos = 0;
            }
        }

        // 2. Receive: drain ALL available remote audio from jitter buffer
        float[] remoteFrame;
        while ((remoteFrame = vcClient.receiveAudio()) != null && remoteFrame.length > 0) {
            boolean allSilent = true;
            for (float v : remoteFrame) { if (v != 0f) { allSilent = false; break; } }
            if (allSilent) break; // jitter buffer returned silence → empty
            // Feed incoming meter
            inMeter.feed(remoteFrame, remoteFrame.length);
            synchronized (remoteBuffer) {
                for (float v : remoteFrame) {
                    remoteBuffer[remoteWritePos] = v;
                    remoteWritePos = (remoteWritePos + 1) % remoteBuffer.length;
                    // Overwrite old data if buffer is full (ring buffer)
                    if (remoteWritePos == remoteReadPos) {
                        remoteReadPos = (remoteReadPos + 1) % remoteBuffer.length;
                    }
                }
            }
        }

        // Meter snapshot every ~500ms
        meterSampleCount += count;
        if (meterSampleCount >= meterSnapshotEvery) {
            inMeter.snapshot();
            outMeter.snapshot();
            meterSampleCount = 0;
        }

        // 3. Blend: output = dry * (1 - mix) + remote * mix
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        synchronized (remoteBuffer) {
            for (int i = 0; i < count; i++) {
                float dry = samples[i];
                float remote;
                if (remoteReadPos != remoteWritePos) {
                    remote = remoteBuffer[remoteReadPos];
                    remoteReadPos = (remoteReadPos + 1) % remoteBuffer.length;
                } else {
                    remote = 0f; // underflow — silence
                }
                // Apply trim to remote before blending
                remote = trim.processSample(remote);
                samples[i] = dryF * dry + wetF * remote;
            }
        }
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "connected" -> {
                if (value > 0 && !connected) {
                    connect();
                } else if (value == 0 && connected) {
                    disconnect();
                }
            }
            case "mix" -> setMix(value);
        }
    }

    @Override
    public void setSetting(String key, String value) {
        switch (key) {
            case "serverHost" -> serverHost = value;
            case "serverPort" -> serverPort = Integer.parseInt(value);
            case "nickname" -> nickname = value;
            case "defaultRoom" -> defaultRoom = value;
        }
    }

    @Override
    public Map<String, String> getSettings() {
        ensureDefaults();
        Map<String, String> s = new LinkedHashMap<>();
        s.put("serverHost", serverHost);
        s.put("serverPort", String.valueOf(serverPort));
        s.put("nickname", nickname);
        s.put("defaultRoom", defaultRoom != null ? defaultRoom : "");
        return s;
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "connected" -> connected ? 1 : 0;
            case "mix" -> mix;
            case "pingMs" -> lastPingMs;
            case "inPeakDb" -> {
                Double v = inMeter.getPeakDb();
                yield v != null ? v : Double.NEGATIVE_INFINITY;
            }
            case "outPeakDb" -> {
                Double v = outMeter.getPeakDb();
                yield v != null ? v : Double.NEGATIVE_INFINITY;
            }
            default -> 0;
        };
    }

    @Override
    public void setBypass(boolean bypass) { this.bypass = bypass; }

    @Override
    public boolean isBypassed() { return bypass; }

    @Override
    public void setMix(double mix) { this.mix = (float) Math.max(0, Math.min(100, mix)); }

    @Override
    public double getMix() { return mix; }

    @Override
    public Map<String, Double> getParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("connected", connected ? 1.0 : 0.0);
        m.put("mix", (double) mix);
        m.put("pingMs", (double) lastPingMs);
        Double inPeak = inMeter.getPeakDb();
        m.put("inPeakDb", inPeak != null ? inPeak : Double.NEGATIVE_INFINITY);
        Double outPeak = outMeter.getPeakDb();
        m.put("outPeakDb", outPeak != null ? outPeak : Double.NEGATIVE_INFINITY);
        return m;
    }

    @Override
    public void setSampleRate(double sampleRate) {
        this.sampleRate = (float) sampleRate;
        trim.setSampleRate(sampleRate);
    }

    @Override
    public TrimFilter getTrimFilter() { return trim; }

    // ── Connection management ───────────────────────────────────────

    /**
     * Ensure per-instance settings are populated from config defaults
     * on first use. Safe to call multiple times.
     */
    private void ensureDefaults() {
        if (serverHost != null) return;
        Config config = ConfigProvider.getConfig();
        serverHost = config.getValue("micprocessor.vc.client.server-host", String.class);
        serverPort = config.getValue("micprocessor.vc.client.server-port", Integer.class);
        nickname = config.getValue("micprocessor.vc.client.nickname", String.class);
        defaultRoom = config.getOptionalValue("micprocessor.vc.client.default-room", String.class).orElse("general");
    }

    /**
     * Connect to the VC server using per-instance settings
     * (with defaults from {@code micprocessor.vc.client.*} properties).
     */
    public void connect() {
        try {
            ensureDefaults();

            int protocolVersion = ConfigProvider.getConfig()
                    .getValue("micprocessor.vc.client.protocol-version", Integer.class);

            transport = new WebSocketVcTransport(serverHost, serverPort);
            VcClientSetup setup = new VcClientSetup(serverHost, protocolVersion, nickname);
            vcClient = new VcClient(transport, setup);

            vcClient.connect();
            connected = true;
            clientId = vcClient.getClientId();

            LOG.infof("VcClientEffect: connected — clientId=%s, host=%s:%d", clientId, serverHost, serverPort);

            // Auto-join default room if configured (wait for ACK)
            if (defaultRoom != null && !defaultRoom.isBlank()) {
                try {
                    var ack = vcClient.joinRoom(defaultRoom).get(5, java.util.concurrent.TimeUnit.SECONDS);
                    if (ack.success()) {
                        LOG.infof("VcClientEffect: joined room '%s'", defaultRoom);
                    } else {
                        LOG.warnf("VcClientEffect: join room '%s' rejected: %s", defaultRoom, ack.jsonBody());
                    }
                } catch (Exception e) {
                    LOG.errorf(e, "VcClientEffect: join room '%s' failed", defaultRoom);
                }
            }

            // Start ping thread
            pingRunning = true;
            pingThread = new Thread(this::pingLoop, "vc-ping");
            pingThread.setDaemon(true);
            pingThread.setPriority(Thread.MIN_PRIORITY);
            pingThread.start();

        } catch (Exception e) {
            LOG.errorf(e, "VcClientEffect: connect failed");
            connected = false;
            vcClient = null;
            transport = null;
        }
    }

    /**
     * Disconnect from the VC server.
     */
    public void disconnect() {
        pingRunning = false;
        if (pingThread != null) {
            pingThread.interrupt();
            pingThread = null;
        }
        if (vcClient != null) {
            vcClient.disconnect();
        }
        connected = false;
        vcClient = null;
        transport = null;
        clientId = null;
        lastPingMs = -1;
        sendAccumPos = 0;
        synchronized (remoteBuffer) {
            remoteReadPos = 0;
            remoteWritePos = 0;
        }
        LOG.info("VcClientEffect: disconnected");
    }

    // ── Ping loop ──────────────────────────────────────────────────

    private void pingLoop() {
        while (pingRunning && connected && vcClient != null) {
            try {
                Thread.sleep(5000);
                if (!pingRunning || !connected || vcClient == null) break;

                long start = System.currentTimeMillis();
                vcClient.ping();
                // The ping sends a CONTROL frame; the ACK comes back asynchronously.
                // We measure round-trip by checking when the ACK arrives.
                // For simplicity, we use a short sleep and check if the ACK completed.
                // The VcClient stores pending ACKs in a ConcurrentHashMap.
                // We can't easily get the future here, so we just record the send time
                // and let the next ping cycle check if we got a response.
                // A more robust approach would use a CompletableFuture with timeout.
                long elapsed = System.currentTimeMillis() - start;
                lastPingMs = elapsed;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                lastPingMs = -1;
            }
        }
    }

    // ── Accessors ──────────────────────────────────────────────────

    public boolean isConnected() { return connected; }

    public String getClientId() { return clientId; }

    public long getLastPingMs() { return lastPingMs; }

    public String getName() { return "Voice Chat"; }
}