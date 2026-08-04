package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link GainEffect}.
 */
class GainEffectTest {

    private GainEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new GainEffect();
    }

    // ── Test A: noise in, something out ─────────────────────────────

    @Test
    @DisplayName("Noise in produces non-silent, non-identical output")
    void noiseInProducesOutput() {
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.setParam("gainDb", 3); // +3 dB to ensure difference from unity
        effect.process(input, 1024);
        assertFalse(NoiseBuffer.isSilent(input, 1024), "Output should not be silent");
        assertTrue(NoiseBuffer.differs(input, original, 1024), "Output should differ from input");
    }

    // ── Test B: different noise, different output ───────────────────

    @Test
    @DisplayName("Different noise produces different output")
    void differentNoiseDifferentOutput() {
        effect.setParam("gainDb", 3);
        float[] inputA = noise42.generate(1024);
        float[] inputB = noise99.generate(1024);
        effect.process(inputA, 1024);
        float[] outputA = inputA.clone();
        effect = new GainEffect();
        effect.setParam("gainDb", 3);
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024), "Different inputs should produce different outputs");
    }

    // ── Test C: param change detection ──────────────────────────────

    @Test
    @DisplayName("gainDb=6 changes output")
    void gainDb6ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.setParam("gainDb", 3);
        effect.process(baseline, 1024);

        effect = new GainEffect();
        effect.setParam("gainDb", 6);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024), "gainDb=6 should differ from gainDb=3");
    }

    @Test
    @DisplayName("gainDb=-24 changes output")
    void gainDbMinus24ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.setParam("gainDb", 3);
        effect.process(baseline, 1024);

        effect = new GainEffect();
        effect.setParam("gainDb", -24);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024), "gainDb=-24 should differ from gainDb=3");
    }

    @Test
    @DisplayName("mix=0 produces fully dry (original) signal")
    void mixZeroIsFullyDry() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("gainDb", 12);
        effect.setParam("mix", 0);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.identical(input, original, 1024), "mix=0 should pass through unchanged");
    }

    @Test
    @DisplayName("mix=50 differs from mix=100 and mix=0")
    void mix50Differs() {
        float[] input = noise99.generate(1024);
        effect.setParam("gainDb", 6);

        float[] mix100 = input.clone();
        effect.setParam("mix", 100);
        effect.process(mix100, 1024);

        float[] mix50 = input.clone();
        effect = new GainEffect();
        effect.setParam("gainDb", 6);
        effect.setParam("mix", 50);
        effect.process(mix50, 1024);

        float[] mix0 = input.clone();
        effect = new GainEffect();
        effect.setParam("gainDb", 6);
        effect.setParam("mix", 0);
        effect.process(mix0, 1024);

        assertTrue(NoiseBuffer.differs(mix50, mix100, 1024), "mix=50 should differ from mix=100");
        assertTrue(NoiseBuffer.differs(mix50, mix0, 1024), "mix=50 should differ from mix=0");
    }

    // ── Boilerplate ─────────────────────────────────────────────────

    @Test
    @DisplayName("Bypass passthrough")
    void bypassPassthrough() {
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.setParam("gainDb", 12);
        effect.setBypass(true);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.identical(input, original, 1024), "Bypassed effect should not modify buffer");
    }

    @Test
    @DisplayName("Mix clamping to 0-100")
    void mixClamping() {
        effect.setMix(150);
        assertEquals(100, effect.getMix(), 0.001);
        effect.setMix(-10);
        assertEquals(0, effect.getMix(), 0.001);
        effect.setMix(50);
        assertEquals(50, effect.getMix(), 0.001);
    }

    @Test
    @DisplayName("getParams contains expected keys")
    void getParamsContainsExpectedKeys() {
        Map<String, Double> params = effect.getParams();
        assertNotNull(params);
        assertTrue(params.containsKey("gainDb"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('gain') returns GainEffect")
    void effectChainCreatesGainEffect() {
        AudioEffect e = EffectChain.createEffect("gain");
        assertNotNull(e);
        assertInstanceOf(GainEffect.class, e);
    }
}
