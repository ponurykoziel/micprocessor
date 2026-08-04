package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link DistortionEffect}.
 */
class DistortionEffectTest {

    private DistortionEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new DistortionEffect();
    }

    // ── Test A ──────────────────────────────────────────────────────

    @Test
    @DisplayName("Noise in produces non-silent, non-identical output")
    void noiseInProducesOutput() {
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.process(input, 1024);
        assertFalse(NoiseBuffer.isSilent(input, 1024), "Output should not be silent");
        assertTrue(NoiseBuffer.differs(input, original, 1024), "Output should differ from input");
    }

    // ── Test B ──────────────────────────────────────────────────────

    @Test
    @DisplayName("Different noise produces different output")
    void differentNoiseDifferentOutput() {
        float[] inputA = noise42.generate(1024);
        float[] inputB = noise99.generate(1024);
        effect.process(inputA, 1024);
        float[] outputA = inputA.clone();
        effect = new DistortionEffect();
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
    }

    // ── Test C: param change detection ──────────────────────────────

    @Test
    @DisplayName("drive=90 changes output")
    void drive90ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new DistortionEffect();
        effect.setParam("drive", 90);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("drive=0 changes output")
    void drive0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new DistortionEffect();
        effect.setParam("drive", 0);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("tone=0 changes output")
    void tone0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new DistortionEffect();
        effect.setParam("tone", 0);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("tone=100 changes output")
    void tone100ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new DistortionEffect();
        effect.setParam("tone", 100);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("level=10 changes output")
    void level10ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new DistortionEffect();
        effect.setParam("level", 10);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("mode=0 (soft) changes output")
    void mode0SoftChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new DistortionEffect();
        effect.setParam("mode", 0);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("mode=2 (fold) changes output")
    void mode2FoldChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new DistortionEffect();
        effect.setParam("mode", 2);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("mode=3 (tube) changes output")
    void mode3TubeChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new DistortionEffect();
        effect.setParam("mode", 3);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("mode=4 (fuzz) changes output")
    void mode4FuzzChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new DistortionEffect();
        effect.setParam("mode", 4);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("mix=0 produces fully dry signal")
    void mixZeroIsFullyDry() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 0);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.identical(input, original, 1024));
    }

    @Test
    @DisplayName("mix=50 differs from mix=100 and mix=0")
    void mix50Differs() {
        float[] input = noise99.generate(1024);

        float[] mix100 = input.clone();
        effect.setParam("mix", 100);
        effect.process(mix100, 1024);

        float[] mix50 = input.clone();
        effect = new DistortionEffect();
        effect.setParam("mix", 50);
        effect.process(mix50, 1024);

        float[] mix0 = input.clone();
        effect = new DistortionEffect();
        effect.setParam("mix", 0);
        effect.process(mix0, 1024);

        assertTrue(NoiseBuffer.differs(mix50, mix100, 1024));
        assertTrue(NoiseBuffer.differs(mix50, mix0, 1024));
    }

    // ── Boilerplate ─────────────────────────────────────────────────

    @Test
    @DisplayName("Bypass passthrough")
    void bypassPassthrough() {
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.setBypass(true);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.identical(input, original, 1024));
    }

    @Test
    @DisplayName("Mix clamping to 0-100")
    void mixClamping() {
        effect.setMix(150);
        assertEquals(100, effect.getMix(), 0.001);
        effect.setMix(-10);
        assertEquals(0, effect.getMix(), 0.001);
    }

    @Test
    @DisplayName("getParams contains expected keys")
    void getParamsContainsExpectedKeys() {
        Map<String, Double> params = effect.getParams();
        assertNotNull(params);
        assertTrue(params.containsKey("drive"));
        assertTrue(params.containsKey("tone"));
        assertTrue(params.containsKey("level"));
        assertTrue(params.containsKey("mode"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('distortion') returns DistortionEffect")
    void effectChainCreatesDistortionEffect() {
        AudioEffect e = EffectChain.createEffect("distortion");
        assertNotNull(e);
        assertInstanceOf(DistortionEffect.class, e);
    }
}
