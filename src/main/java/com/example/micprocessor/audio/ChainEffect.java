package com.example.micprocessor.audio;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An effect that wraps an entire preset's effect chain as a single unit.
 * <p>
 * The inner chain is rebuilt from {@link EffectSnapshot} list when the
 * preset is selected. Loop detection is handled by the resource layer
 * before calling {@link #rebuildFrom(List)}.
 * </p>
 */
public class ChainEffect implements AudioEffect {

    private String presetId;
    private final EffectChain innerChain = new EffectChain();
    private boolean bypass;
    private double mix = 100;

    // ── AudioEffect implementation ─────────────────────────────────

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;
        innerChain.process(samples, count);
    }

    @Override
    public void setParam(String key, double value) {
        // presetId is set via setPresetId(String), not through double params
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
        this.mix = mix;
    }

    @Override
    public double getMix() {
        return mix;
    }

    @Override
    public Map<String, Double> getParams() {
        return Map.of();
    }

    @Override
    public void setSampleRate(double sampleRate) {
        innerChain.setSampleRate(sampleRate);
    }

    // ── Chain-specific ──────────────────────────────────────────────

    public String getPresetId() {
        return presetId;
    }

    public void setPresetId(String presetId) {
        this.presetId = presetId;
    }

    /**
     * Rebuild the inner chain from a list of snapshots.
     * Called by the resource layer after loop detection.
     */
    public void rebuildFrom(List<EffectSnapshot> snapshots) {
        innerChain.clear();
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
            if (effect instanceof ChainEffect ce && s.innerChain() != null) {
                ce.setPresetId(s.chainPresetId());
                ce.rebuildFrom(s.innerChain());
            }
            innerChain.add(s.type(), effect);
        }
    }

    /**
     * Capture the inner chain as a list of snapshots (for serialization).
     */
    public List<EffectSnapshot> getInnerChainSnapshots() {
        List<EffectSnapshot> snapshots = new ArrayList<>();
        for (EffectChain.Entry e : innerChain.getEntries()) {
            snapshots.add(EffectSnapshot.from(e));
        }
        return snapshots;
    }
}
