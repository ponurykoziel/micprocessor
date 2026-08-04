package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link LimiterEffect}.
 */
class LimiterEffectTest {

    private LimiterEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new LimiterEffect();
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
        effect = new LimiterEffect();
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
    }

    @Test
    @DisplayName("threshold=-20 changes output")
    void thresholdMinus20ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new LimiterEffect();
        effect.setParam("threshold", -20);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("threshold=0 changes output")
    void threshold0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new LimiterEffect();
        effect.setParam("threshold", 0);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("release=5 changes output")
    void release5ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new LimiterEffect();
        effect.setParam("release", 5);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("release=400 changes output")
    void release400ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new LimiterEffect();
        effect.setParam("release", 400);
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
        effect = new LimiterEffect();
        effect.setParam("mix", 50);
        effect.process(mix50, 1024);
        float[] mix0 = input.clone();
        effect = new LimiterEffect();
        effect.setParam("mix", 0);
        effect.process(mix0, 1024);
        assertTrue(NoiseBuffer.differs(mix50, mix100, 1024));
        assertTrue(NoiseBuffer.differs(mix50, mix0, 1024));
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
        assertTrue(params.containsKey("threshold"));
        assertTrue(params.containsKey("release"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('limiter') returns LimiterEffect")
    void effectChainCreatesLimiterEffect() {
        AudioEffect e = EffectChain.createEffect("limiter");
        assertNotNull(e);
        assertInstanceOf(LimiterEffect.class, e);
    }
}
