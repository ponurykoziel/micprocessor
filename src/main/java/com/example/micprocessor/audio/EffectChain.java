package com.example.micprocessor.audio;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * An ordered chain of audio effects implementing the Composite pattern.
 * <p>
 * {@code EffectChain} itself implements {@link AudioEffect}, so chains can be
 * nested inside other chains. The chain is platform-agnostic — it operates on
 * {@code float[]} buffers and has no dependency on JVM or Web Audio specifics.
 * </p>
 * <p>
 * Thread safety: the entries list is replaced atomically on mutation.
 * The processing thread sees a consistent snapshot via a volatile read.
 * </p>
 */
public class EffectChain implements AudioEffect {

    private final AtomicInteger idSeq = new AtomicInteger(1);
    private volatile List<Entry> entries = List.of();
    private boolean bypass;

    // ── Entry ──────────────────────────────────────────────────────

    /**
     * A single slot in the chain: a unique ID, a type tag, and the effect instance.
     */
    public static final class Entry {
        private final int id;
        private final String type;
        private final AudioEffect effect;

        Entry(int id, String type, AudioEffect effect) {
            this.id = id;
            this.type = type;
            this.effect = effect;
        }

        public int id()        { return id; }
        public String type()   { return type; }
        public AudioEffect effect() { return effect; }
    }

    // ── Factory ────────────────────────────────────────────────────

    /** Create a new effect instance by type name. */
    public static AudioEffect createEffect(String type) {
        return switch (type) {
            case "gain"        -> new GainEffect();
            case "eq"          -> new EqEffect();
            case "distortion"  -> new DistortionEffect();
            case "compressor"  -> new CompressorEffect();
            case "limiter"     -> new LimiterEffect();
            case "delay"       -> new DelayEffect();
            case "noisegate"  -> new NoiseGateEffect();
            case "phaser"     -> new PhaserEffect();
            case "reverb"     -> new ReverbEffect();
            case "chorus"     -> new ChorusEffect();
            case "bitcrusher" -> new BitcrusherEffect();
            case "ringmod"    -> new RingModulatorEffect();
            case "phaseinvert" -> new PhaseInverterEffect();
            case "twincomp"   -> new TwinCompressorEffect();
            case "pitchshift" -> new PitchShifterEffect();
            case "chain"     -> new ChainEffect();
            case "vc"        -> new VcClientEffect();
            default -> throw new IllegalArgumentException("Unknown effect type: " + type);
        };
    }

    // ── Chain manipulation ─────────────────────────────────────────

    /**
     * Append an effect to the end of the chain.
     * @return the created entry (contains the auto-assigned ID).
     */
    public synchronized Entry add(String type, AudioEffect effect) {
        int id = idSeq.getAndIncrement();
        Entry entry = new Entry(id, type, effect);
        List<Entry> next = new ArrayList<>(entries);
        next.add(entry);
        this.entries = Collections.unmodifiableList(next);
        return entry;
    }

    /** Remove the effect with the given ID. */
    public synchronized boolean remove(int id) {
        List<Entry> next = new ArrayList<>(entries);
        boolean removed = next.removeIf(e -> e.id == id);
        if (removed) {
            this.entries = Collections.unmodifiableList(next);
        }
        return removed;
    }

    /**
     * Reorder the chain so that effect IDs appear in the given order.
     * All existing IDs must be present; extras are ignored.
     */
    public synchronized void reorder(List<Integer> ids) {
        Map<Integer, Entry> byId = new LinkedHashMap<>();
        for (Entry e : entries) {
            byId.put(e.id, e);
        }
        List<Entry> next = new ArrayList<>();
        for (int id : ids) {
            Entry e = byId.get(id);
            if (e != null) {
                next.add(e);
                byId.remove(id);
            }
        }
        // Append any remaining (shouldn't happen if ids covers all)
        next.addAll(byId.values());
        this.entries = Collections.unmodifiableList(next);
    }

    /** Remove all effects from the chain. */
    public synchronized void clear() {
        this.entries = List.of();
    }

    /** Notify the chain of the sample rate (propagates to all effects). */
    public void setSampleRate(double sampleRate) {
        for (Entry e : entries) {
            e.effect.setSampleRate(sampleRate);
        }
    }

    // ── Accessors ──────────────────────────────────────────────────

    /** Snapshot of current entries (safe for iteration). */
    public List<Entry> getEntries() {
        return entries; // already unmodifiable
    }

    /** Find an entry by ID, or {@code null}. */
    public Entry getEntry(int id) {
        for (Entry e : entries) {
            if (e.id == id) return e;
        }
        return null;
    }

    public int size() {
        return entries.size();
    }

    // ── AudioEffect implementation ─────────────────────────────────

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;
        List<Entry> snapshot = this.entries; // volatile read
        for (Entry e : snapshot) {
            if (!e.effect.isBypassed()) {
                e.effect.process(samples, count);
            }
        }
    }

    @Override
    public void setParam(String key, double value) {
        // Chain-level params are not used; route through getEntry(id).effect().setParam()
    }

    @Override
    public double getParam(String key) {
        return 0;
    }

    @Override
    public void setBypass(boolean bypass) {
        this.bypass = bypass;
    }

    @Override
    public boolean isBypassed() {
        return bypass;
    }

    @Override
    public void setMix(double mix) {
        // Chain-level mix is not used; route through getEntry(id).effect().setMix()
    }

    @Override
    public double getMix() {
        return 100;
    }

    @Override
    public Map<String, Double> getParams() {
        return Map.of();
    }
}
