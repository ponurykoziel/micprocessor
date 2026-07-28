package com.example.micprocessor.audio;

import com.example.micprocessor.vc.client.VcClient;

import org.jboss.logging.Logger;

/**
 * Audio source that reads float32 PCM from a voice chat server via
 * {@link VcClient#receiveAudio()}.
 * <p>
 * The VC protocol delivers 480-sample frames (10 ms at 48 kHz).
 * The pipeline reads larger buffers (e.g. 1024), so this source
 * copies the 480-sample frame into the buffer and zero-fills the
 * remainder — matching the behaviour of {@link WebAudioSource}.
 * </p>
 * <p>
 * Connection lifecycle: {@link #start()} calls {@link VcClient#connect()}
 * (guarded by {@link VcClient#isHandshaked()} so it is a no-op if the
 * shared VcClient was already connected by the sink). {@link #close()}
 * calls {@link VcClient#disconnect()}.
 * </p>
 */
public class VcClientSource implements AudioSource {

    private static final Logger LOG = Logger.getLogger(VcClientSource.class);

    private final VcClient vcClient;
    private AudioFormatSpec format;

    public VcClientSource(VcClient vcClient) {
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
            throw new RuntimeException("VcClientSource: connect failed", e);
        }
    }

    @Override
    public void stop() {
        // No-op — disconnect happens in close()
    }

    @Override
    public void close() {
        vcClient.disconnect();
        LOG.info("VcClientSource: closed");
    }

    @Override
    public int read(float[] buffer) {
        float[] frame = vcClient.receiveAudio();
        int frames = Math.min(frame.length, buffer.length);
        System.arraycopy(frame, 0, buffer, 0, frames);
        for (int i = frames; i < buffer.length; i++) {
            buffer[i] = 0f;
        }
        return buffer.length;
    }

    @Override
    public AudioFormatSpec getFormat() {
        return format;
    }

    @Override
    public String getName() {
        return "Voice Chat";
    }
}