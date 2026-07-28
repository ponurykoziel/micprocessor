package com.example.micprocessor.audio;

import com.example.micprocessor.vc.client.VcClientConfig;
import com.example.micprocessor.vc.client.VcClientSetup;
import com.example.micprocessor.vc.transport.VcTransport;
import com.example.micprocessor.websocket.WebAudioSessionRegistry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

/**
 * CDI producer that selects the active {@link AudioPipeline} implementation.
 * <p>
 * When {@code micprocessor.audio.enabled} is {@code true} (the default),
 * a {@link PluggableAudioPipeline} backed by {@code javax.sound.sampled} is used.
 * When {@code false}, a {@link MockAudioPipeline} with fake devices and
 * in-memory state is used instead.
 * </p>
 * <p>
 * <b>No audio hardware is touched at startup.</b> The pipeline instance is
 * created lazily on first injection — which only happens when the user
 * navigates to a live audio page and the browser calls {@code /api/audio/*}.
 * Device enumeration and line opening happen only on explicit user action
 * (clicking "Scan Devices" or "Start Pipeline").
 * </p>
 */
@ApplicationScoped
public class AudioPipelineProducer {

    private static final Logger LOG = Logger.getLogger(AudioPipelineProducer.class);

    @ConfigProperty(name = "micprocessor.audio.enabled", defaultValue = "true")
    boolean audioEnabled;

    @Inject
    WebAudioSessionRegistry webRegistry;

    @Inject
    VcTransport vcTransport;

    @Inject
    VcClientConfig vcClientConfig;

    private volatile AudioPipeline instance;

    @Produces
    @ApplicationScoped
    public AudioPipeline produce() {
        AudioPipeline p = instance;
        if (p == null) {
            synchronized (this) {
                p = instance;
                if (p == null) {
                    if (audioEnabled) {
                        LOG.info("Audio enabled — creating PluggableAudioPipeline (no hardware touched yet)");
                        VcClientSetup vcSetup = new VcClientSetup(
                                vcClientConfig.getServerHost(),
                                vcClientConfig.getProtocolVersion(),
                                vcClientConfig.getNickname());
                        p = new PluggableAudioPipeline(webRegistry, vcTransport, vcSetup);
                    } else {
                        LOG.info("Audio disabled — creating MockAudioPipeline");
                        p = new MockAudioPipeline();
                    }
                    instance = p;
                }
            }
        }
        return p;
    }
}
