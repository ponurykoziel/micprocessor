package com.example.micprocessor.audio;

import com.example.micprocessor.vc.client.VcClient;
import com.example.micprocessor.vc.protocol.VcFrame;

import org.jboss.logging.Logger;

import java.util.Arrays;

/**
 * Audio sink that sends float32 PCM to a voice chat server via
 * {@link VcClient#sendAudio(float[])}.
 * <p>
 * The pipeline writes arbitrary-size buffers (e.g. 1024 samples).
 * The VC protocol requires 480-sample frames. This sink buffers
 * incoming samples and, once 480 have accumulated, sends a complete
 * VC audio frame. Leftover samples remain buffered until the next
 * write.
 * </p>
 * <p>
 * Connection lifecycle mirrors {@link VcClientSource}: {@link #start()}
 * calls {@link VcClient#connect()} (no-op if already connected),
 * {@link #close()} calls {@link VcClient#disconnect()}.
 * </p>
 */
public class VcClientSink implements AudioSink {

    private static final Logger LOG = Logger.getLogger(VcClientSink.class);

    private final VcClient vcClient;
    private AudioFormatSpec format;

    /** Accumulation buffer for chunking into 480-sample VC frames. */
    private final float[] accum = new float[VcFrame.FRAME_SAMPLES];
    private int accumPos = 0;

    public VcClientSink(VcClient vcClient) {
        this.vcClient = vcClient;
    }

    @Override
    public void open(AudioFormatSpec format) {
        this.format = format;
    }

    @Override
    public void start() {
        try {
            if (!vcClient.isHandshaked()) {
                vcClient.connect();
            }
        } catch (Exception e) {
            throw new RuntimeException("VcClientSink: connect failed", e);
        }
    }

    @Override
    public void stop() {
        // No-op — disconnect happens in close()
    }

    @Override
    public void close() {
        vcClient.disconnect();
        accumPos = 0;
        LOG.info("VcClientSink: closed");
    }

    @Override
    public void write(float[] buffer, int count) {
        for (int i = 0; i < count; i++) {
            accum[accumPos++] = buffer[i];
            if (accumPos == VcFrame.FRAME_SAMPLES) {
                vcClient.sendAudio(Arrays.copyOf(accum, VcFrame.FRAME_SAMPLES));
                accumPos = 0;
            }
        }
    }

    @Override
    public String getName() {
        return "Voice Chat";
    }
}