package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable snapshot of a single effect's full state.
 * Used for serializing/deserializing the effect chain to/from presets.
 */
public record EffectSnapshot(
    String type,
    boolean bypassed,
    double mix,
    Map<String, Double> params,
    boolean trimBypassed,
    Map<String, Double> trimParams
) {
    public EffectSnapshot {
        // Defensive copies
        params = params != null ? Map.copyOf(params) : Map.of();
        trimParams = trimParams != null ? Map.copyOf(trimParams) : Map.of();
    }

    /** Create a snapshot from an EffectChain entry. */
    public static EffectSnapshot from(EffectChain.Entry entry) {
        var effect = entry.effect();
        TrimFilter trim = effect.getTrimFilter();
        boolean trimBypassed = trim != null ? trim.isBypassed() : true;
        Map<String, Double> trimParams = trim != null ? trim.getParams() : Map.of();
        return new EffectSnapshot(
            entry.type(),
            effect.isBypassed(),
            effect.getMix(),
            new LinkedHashMap<>(effect.getParams()),
            trimBypassed,
            new LinkedHashMap<>(trimParams)
        );
    }
}
