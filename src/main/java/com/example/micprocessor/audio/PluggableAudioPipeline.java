package com.example.micprocessor.audio;

import com.example.micprocessor.vc.client.VcClient;
import com.example.micprocessor.vc.client.VcClientSetup;
import com.example.micprocessor.vc.transport.VcTransport;
import com.example.micprocessor.websocket.WebAudioSessionRegistry;
import org.jboss.logging.Logger;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Unified audio pipeline with pluggable source, sink, and effect chain.
 * <p>
 * The pipeline connects any {@link AudioSource} to any {@link AudioSink}
 * through an {@link EffectChain}. Both source and sink are platform-agnostic
 * interfaces — JVM and Web Audio implementations can be swapped freely.
 * </p>
 * <p>
 * Metering is delegated to a {@link MeterEngine} that computes peak, RMS,
 * and LUFS on configurable intervals.
 * </p>
 */
public class PluggableAudioPipeline implements AudioPipeline {

    private static final Logger LOG = Logger.getLogger(PluggableAudioPipeline.class);
    private static final int BUFFER_FRAMES = 1024;
    private static final String WEB_DEVICE_NAME = "Web (browser)";
    static final String VC_DEVICE_NAME = "Voice Chat";

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean muted = new AtomicBoolean(false);
    private volatile double volume = 1.0;

    private AudioSource source;
    private AudioSink sink;
    private final EffectChain chain = new EffectChain();

    private final MeterEngine inputMeter = new MeterEngine();
    private final MeterEngine outputMeter = new MeterEngine();

    private Thread processingThread;
    private volatile String currentInputName;
    private volatile String currentOutputName;
    private volatile AudioFormatSpec activeFormat;

    private final WebAudioSessionRegistry webRegistry;

    // VC integration
    private final VcTransport vcTransport;
    private final VcClientSetup vcClientSetup;
    private VcClient sharedVcClient;

    // ── Constructors ───────────────────────────────────────────────

    public PluggableAudioPipeline() {
        this.webRegistry = null;
        this.vcTransport = null;
        this.vcClientSetup = null;
    }

    public PluggableAudioPipeline(AudioSource source, AudioSink sink) {
        this.source = source;
        this.sink = sink;
        this.webRegistry = null;
        this.vcTransport = null;
        this.vcClientSetup = null;
    }

    public PluggableAudioPipeline(WebAudioSessionRegistry webRegistry) {
        this.webRegistry = webRegistry;
        this.vcTransport = null;
        this.vcClientSetup = null;
    }

    public PluggableAudioPipeline(WebAudioSessionRegistry webRegistry,
                                  VcTransport vcTransport,
                                  VcClientSetup vcClientSetup) {
        this.webRegistry = webRegistry;
        this.vcTransport = vcTransport;
        this.vcClientSetup = vcClientSetup;
    }

    // ── Setters for late binding ───────────────────────────────────

    public void setSource(AudioSource source) { this.source = source; }
    public void setSink(AudioSink sink) { this.sink = sink; }

    public EffectChain getChain() { return chain; }

    // ── Device enumeration ─────────────────────────────────────────

    @Override
    public List<Map<String, String>> listInputDevices() {
        List<Map<String, String>> devices = JvmDeviceLister.listInputs();
        appendWebDevice(devices, "input");
        appendVcDevice(devices, "input");
        return devices;
    }

    @Override
    public List<Map<String, String>> listOutputDevices() {
        List<Map<String, String>> devices = JvmDeviceLister.listOutputs();
        appendWebDevice(devices, "output");
        appendVcDevice(devices, "output");
        return devices;
    }

    private static void appendWebDevice(List<Map<String, String>> devices, String kind) {
        Map<String, String> web = new LinkedHashMap<>();
        web.put("name", "Web (browser)");
        web.put("description", "Browser " + kind + " via Web Audio API");
        web.put("vendor", "MicProcessor Web Audio");
        devices.add(web);
    }

    private static void appendVcDevice(List<Map<String, String>> devices, String kind) {
        Map<String, String> vc = new LinkedHashMap<>();
        vc.put("name", VC_DEVICE_NAME);
        vc.put("description", "Voice chat " + kind + " via VC protocol (48 kHz)");
        vc.put("vendor", "MicProcessor Voice Chat");
        devices.add(vc);
    }

    // ── Lifecycle ──────────────────────────────────────────────────

    @Override
    public void start(String inputName, String outputName) {
        if (running.get()) return;

        try {
            boolean vcInput = VC_DEVICE_NAME.equals(inputName);
            boolean vcOutput = VC_DEVICE_NAME.equals(outputName);
            boolean useVc = vcInput || vcOutput;

            // VC protocol is 48 kHz; otherwise CD quality (44.1 kHz)
            AudioFormatSpec fmt = useVc ? AudioFormatSpec.vcQuality() : AudioFormatSpec.cdQuality();
            activeFormat = fmt;

            // Lazily create shared VcClient if VC is selected
            if (useVc && sharedVcClient == null && vcTransport != null && vcClientSetup != null) {
                sharedVcClient = new VcClient(vcTransport, vcClientSetup);
            }

            // Resolve source: VC, Web, or JVM
            if (source == null) {
                if (vcInput && sharedVcClient != null) {
                    source = new VcClientSource(sharedVcClient);
                } else if (WEB_DEVICE_NAME.equals(inputName) && webRegistry != null) {
                    source = new WebAudioSource(webRegistry);
                } else {
                    source = new JvmAudioSource(inputName);
                }
            }
            source.open(fmt);
            source.start();

            // Resolve sink: VC, Web, or JVM
            if (sink == null) {
                if (vcOutput && sharedVcClient != null) {
                    sink = new VcClientSink(sharedVcClient);
                } else if (WEB_DEVICE_NAME.equals(outputName) && webRegistry != null) {
                    sink = new WebAudioSink(webRegistry);
                } else {
                    sink = new JvmAudioSink(outputName);
                }
            }
            sink.open(fmt);
            sink.start();

            chain.setSampleRate(fmt.sampleRate());

            this.currentInputName = source.getName();
            this.currentOutputName = sink.getName();

            running.set(true);
            processingThread = new Thread(this::processLoop, "audio-pipeline");
            processingThread.setDaemon(true);
            processingThread.start();

            LOG.infof("Pipeline started. Source: %s, Sink: %s, Format: %s, Chain size: %d",
                    source.getName(), sink.getName(), fmt.describe(), chain.size());
        } catch (Exception e) {
            LOG.error("Failed to start pipeline", e);
            throw new RuntimeException("Audio pipeline start failed: " + e.getMessage(), e);
        }
    }

    @Override
    public void stop() {
        running.set(false);
        if (processingThread != null) {
            try { processingThread.join(2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        if (source != null) { source.stop(); source.close(); source = null; }
        if (sink != null) { sink.stop(); sink.close(); sink = null; }
        // VcClient is shared between source and sink; both close() calls disconnect,
        // which is safe (second disconnect is a no-op). Clear the reference.
        sharedVcClient = null;
        activeFormat = null;
        inputMeter.reset();
        outputMeter.reset();
        LOG.info("Pipeline stopped");
    }

    // ── Voice chat accessors ───────────────────────────────────────

    /**
     * Get the shared {@link VcClient} if one has been created.
     *
     * @return the VcClient, or null if VC is not active
     */
    public VcClient getVcClient() {
        return sharedVcClient;
    }

    @Override
    public boolean isRunning() { return running.get(); }

    // ── Global parameters ──────────────────────────────────────────

    @Override public void setVolume(double v) { this.volume = Math.max(0, v); }
    @Override public void setMuted(boolean m) { this.muted.set(m); }
    @Override public double getVolume() { return volume; }
    @Override public boolean isMuted() { return muted.get(); }
    @Override public String getCurrentInputName() { return currentInputName; }
    @Override public String getCurrentOutputName() { return currentOutputName; }

    @Override
    public String getFormatDescription() {
        AudioFormatSpec fmt = activeFormat;
        return fmt != null ? fmt.describe() : null;
    }

    // ── Level metering ─────────────────────────────────────────────

    @Override public Double getInputPeakDb()  { return inputMeter.getPeakDb(); }
    @Override public Double getInputRmsDb()   { return inputMeter.getRmsDb(); }
    @Override public Double getOutputPeakDb() { return outputMeter.getPeakDb(); }
    @Override public Double getOutputRmsDb()  { return outputMeter.getRmsDb(); }
    @Override public Double getInputLufs()    { return inputMeter.getLufs(); }
    @Override public Double getOutputLufs()   { return outputMeter.getLufs(); }
    @Override public boolean isInputClipping()  { return inputMeter.isClipping(); }
    @Override public boolean isOutputClipping() { return outputMeter.isClipping(); }

    // ── Effect chain API ───────────────────────────────────────────

    @Override
    public void setEffectParam(int effectId, String key, double value) {
        EffectChain.Entry entry = chain.getEntry(effectId);
        if (entry != null) entry.effect().setParam(key, value);
    }

    @Override
    public void setEffectBypass(int effectId, boolean bypass) {
        EffectChain.Entry entry = chain.getEntry(effectId);
        if (entry != null) entry.effect().setBypass(bypass);
    }

    @Override
    public Map<Integer, Map<String, Object>> getEffectStates() {
        Map<Integer, Map<String, Object>> result = new LinkedHashMap<>();
        for (EffectChain.Entry e : chain.getEntries()) {
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("type", e.type());
            state.put("bypassed", e.effect().isBypassed());
            state.put("mix", e.effect().getMix());
            state.put("params", e.effect().getParams());
            result.put(e.id(), state);
        }
        return result;
    }

    @Override
    public void setEffectTrimParam(int effectId, String key, double value) {
        EffectChain.Entry entry = chain.getEntry(effectId);
        if (entry != null) {
            TrimFilter trim = entry.effect().getTrimFilter();
            if (trim != null) trim.setParam(key, value);
        }
    }

    @Override
    public void setEffectTrimBypass(int effectId, boolean bypass) {
        EffectChain.Entry entry = chain.getEntry(effectId);
        if (entry != null) {
            TrimFilter trim = entry.effect().getTrimFilter();
            if (trim != null) trim.setBypass(bypass);
        }
    }

    // ── Chain snapshot (for presets) ────────────────────────────────

    @Override
    public List<EffectSnapshot> getChainSnapshot() {
        List<EffectSnapshot> snapshots = new ArrayList<>();
        for (EffectChain.Entry e : chain.getEntries()) {
            snapshots.add(EffectSnapshot.from(e));
        }
        return snapshots;
    }

    @Override
    public void loadChainSnapshot(List<EffectSnapshot> snapshots) {
        chain.clear();
        if (snapshots == null || snapshots.isEmpty()) return;
        for (EffectSnapshot s : snapshots) {
            AudioEffect effect = EffectChain.createEffect(s.type());
            effect.setBypass(s.bypassed());
            effect.setMix(s.mix());
            for (var param : s.params().entrySet()) {
                effect.setParam(param.getKey(), param.getValue());
            }
            TrimFilter trim = effect.getTrimFilter();
            if (trim != null) {
                trim.setBypass(s.trimBypassed());
                for (var param : s.trimParams().entrySet()) {
                    trim.setParam(param.getKey(), param.getValue());
                }
            }
            if (effect instanceof ChainEffect ce && s.chainPresetId() != null) {
                ce.setPresetId(s.chainPresetId());
                ce.rebuildFrom(s.innerChain());
            }
            chain.add(s.type(), effect);
        }
    }

    // ── Processing loop ────────────────────────────────────────────

    private void processLoop() {
        float[] buffer = new float[BUFFER_FRAMES];
        float sampleRate = activeFormat != null ? activeFormat.sampleRate() : 44100f;
        int meterSampleCount = 0;
        int meterSnapshotEvery = (int) (sampleRate * 0.5); // ~500ms

        while (running.get()) {
            int frames = source.read(buffer);
            if (frames <= 0) {
                try { Thread.sleep(1); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
                continue;
            }

            // Input metering
            inputMeter.feed(buffer, frames);

            // Effect chain
            chain.process(buffer, frames);

            // Master volume + mute
            float vol = muted.get() ? 0 : (float) volume;
            if (vol != 1f) {
                for (int i = 0; i < frames; i++) {
                    buffer[i] *= vol;
                }
            }

            // Output metering
            outputMeter.feed(buffer, frames);

            meterSampleCount += frames;
            if (meterSampleCount >= meterSnapshotEvery) {
                inputMeter.snapshot();
                outputMeter.snapshot();
                meterSampleCount = 0;
            }

            // Write to sink
            sink.write(buffer, frames);
        }
    }
}
