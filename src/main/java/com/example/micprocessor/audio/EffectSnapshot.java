package com.example.micprocessor.audio;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
    Map<String, Double> trimParams,
    String chainPresetId,
    List<EffectSnapshot> innerChain
) {
    public EffectSnapshot {
        params = params != null ? Map.copyOf(params) : Map.of();
        trimParams = trimParams != null ? Map.copyOf(trimParams) : Map.of();
        innerChain = innerChain != null ? List.copyOf(innerChain) : List.of();
    }

    /** Create a snapshot from an EffectChain entry. */
    public static EffectSnapshot from(EffectChain.Entry entry) {
        var effect = entry.effect();
        TrimFilter trim = effect.getTrimFilter();
        boolean trimBypassed = trim != null ? trim.isBypassed() : true;
        Map<String, Double> trimParams = trim != null ? trim.getParams() : Map.of();

        String chainPresetId = null;
        List<EffectSnapshot> innerChain = List.of();
        if (effect instanceof ChainEffect ce) {
            chainPresetId = ce.getPresetId();
            innerChain = ce.getInnerChainSnapshots();
        }

        return new EffectSnapshot(
            entry.type(),
            effect.isBypassed(),
            effect.getMix(),
            new LinkedHashMap<>(effect.getParams()),
            trimBypassed,
            new LinkedHashMap<>(trimParams),
            chainPresetId,
            innerChain
        );
    }
}
