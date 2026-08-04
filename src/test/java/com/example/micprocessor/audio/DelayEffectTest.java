package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link DelayEffect}.
 */
class DelayEffectTest {

    private DelayEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new DelayEffect();
    }

    @Test
    @DisplayName("Noise in produces non-silent, non-identical output")
    void noiseInProducesOutput() {
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.process(input, 1024);
        assertFalse(NoiseBuffer.isSilent(input, 1024));
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("Different noise produces different output")
    void differentNoiseDifferentOutput() {
        float[] inputA = noise42.generate(1024);
        float[] inputB = noise99.generate(1024);
        effect.process(inputA, 1024);
        float[] outputA = inputA.clone();
        effect = new DelayEffect();
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
    }

    // ── Param change: output differs from input ─────────────────────

    @Test
    @DisplayName("time=100 produces output that differs from input")
    void time100ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("time", 100);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("time=800 produces output that differs from input")
    void time800ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("time", 800);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("feedback=0 produces output that differs from input")
    void feedback0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("feedback", 0);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("feedback=80 produces output that differs from input")
    void feedback80ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("feedback", 80);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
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
    @DisplayName("mix=100 differs from mix=30")
    void mix100DiffersFromMix30() {
        float[] input = noise99.generate(1024);
        float[] mix30 = input.clone();
        effect.process(mix30, 1024);
        float[] mix100 = input.clone();
        effect = new DelayEffect();
        effect.setParam("mix", 100);
        effect.process(mix100, 1024);
        assertTrue(NoiseBuffer.differs(mix30, mix100, 1024));
    }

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
        assertTrue(params.containsKey("time"));
        assertTrue(params.containsKey("feedback"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('delay') returns DelayEffect")
    void effectChainCreatesDelayEffect() {
        AudioEffect e = EffectChain.createEffect("delay");
        assertNotNull(e);
        assertInstanceOf(DelayEffect.class, e);
    }
}
