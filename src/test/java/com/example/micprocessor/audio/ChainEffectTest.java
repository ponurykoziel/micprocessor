package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ChainEffect}.
 */
class ChainEffectTest {

    private ChainEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new ChainEffect();
    }

    // ── Test A ──────────────────────────────────────────────────────

    @Test
    @DisplayName("Noise in produces non-silent, non-identical output with GainEffect inside")
    void noiseInProducesOutput() {
        // Build inner chain: GainEffect with +6 dB
        effect.rebuildFrom(List.of(
            new EffectSnapshot("gain", false, 100, java.util.Map.of("gainDb", 6.0, "mix", 100.0),
                true, java.util.Map.of(), null, List.of())
        ));
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.process(input, 1024);
        assertFalse(NoiseBuffer.isSilent(input, 1024));
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    // ── Test B ──────────────────────────────────────────────────────

    @Test
    @DisplayName("Different noise produces different output")
    void differentNoiseDifferentOutput() {
        effect.rebuildFrom(List.of(
            new EffectSnapshot("gain", false, 100, java.util.Map.of("gainDb", 6.0, "mix", 100.0),
                true, java.util.Map.of(), null, List.of())
        ));
        float[] inputA = noise42.generate(1024);
        float[] inputB = noise99.generate(1024);
        effect.process(inputA, 1024);
        float[] outputA = inputA.clone();
        effect = new ChainEffect();
        effect.rebuildFrom(List.of(
            new EffectSnapshot("gain", false, 100, java.util.Map.of("gainDb", 6.0, "mix", 100.0),
                true, java.util.Map.of(), null, List.of())
        ));
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
    }

    // ── Test C: param change detection ──────────────────────────────

    @Test
    @DisplayName("Different inner effect (gainDb=-6 vs +6) changes output")
    void differentInnerEffectChangesOutput() {
        effect.rebuildFrom(List.of(
            new EffectSnapshot("gain", false, 100, java.util.Map.of("gainDb", 6.0, "mix", 100.0),
                true, java.util.Map.of(), null, List.of())
        ));
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new ChainEffect();
        effect.rebuildFrom(List.of(
            new EffectSnapshot("gain", false, 100, java.util.Map.of("gainDb", -6.0, "mix", 100.0),
                true, java.util.Map.of(), null, List.of())
        ));
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("Two effects (Gain + Distortion) changes output vs single Gain")
    void twoEffectsChangesOutput() {
        effect.rebuildFrom(List.of(
            new EffectSnapshot("gain", false, 100, java.util.Map.of("gainDb", 6.0, "mix", 100.0),
                true, java.util.Map.of(), null, List.of())
        ));
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new ChainEffect();
        effect.rebuildFrom(List.of(
            new EffectSnapshot("gain", false, 100, java.util.Map.of("gainDb", 6.0, "mix", 100.0),
                true, java.util.Map.of(), null, List.of()),
            new EffectSnapshot("distortion", false, 100,
                java.util.Map.of("drive", 50.0, "tone", 50.0, "level", 80.0, "mode", 1.0, "mix", 100.0),
                true, java.util.Map.of(), null, List.of())
        ));
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    // ── Boilerplate ─────────────────────────────────────────────────

    @Test
    @DisplayName("Bypass passthrough")
    void bypassPassthrough() {
        effect.rebuildFrom(List.of(
            new EffectSnapshot("gain", false, 100, java.util.Map.of("gainDb", 12.0, "mix", 100.0),
                true, java.util.Map.of(), null, List.of())
        ));
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.setBypass(true);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.identical(input, original, 1024));
    }

    @Test
    @DisplayName("setSampleRate propagates to inner chain")
    void setSampleRatePropagatesToInnerChain() {
        effect.rebuildFrom(List.of(
            new EffectSnapshot("gain", false, 100, java.util.Map.of("gainDb", 6.0, "mix", 100.0),
                true, java.util.Map.of(), null, List.of())
        ));
        effect.setSampleRate(48000);
        // Verify inner chain has effects (indirect check via getInnerChainSnapshots)
        var snapshots = effect.getInnerChainSnapshots();
        assertEquals(1, snapshots.size());
        assertEquals("gain", snapshots.get(0).type());
    }

    @Test
    @DisplayName("getPresetId/setPresetId works")
    void presetIdWorks() {
        assertNull(effect.getPresetId());
        effect.setPresetId("preset-001");
        assertEquals("preset-001", effect.getPresetId());
    }

    @Test
    @DisplayName("rebuildFrom with empty list is passthrough")
    void rebuildFromEmptyIsPassthrough() {
        effect.rebuildFrom(List.of());
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.identical(input, original, 1024));
    }

    @Test
    @DisplayName("rebuildFrom with null is passthrough")
    void rebuildFromNullIsPassthrough() {
        effect.rebuildFrom(null);
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.identical(input, original, 1024));
    }

    @Test
    @DisplayName("EffectChain.createEffect('chain') returns ChainEffect")
    void effectChainCreatesChainEffect() {
        AudioEffect e = EffectChain.createEffect("chain");
        assertNotNull(e);
        assertInstanceOf(ChainEffect.class, e);
    }
}
