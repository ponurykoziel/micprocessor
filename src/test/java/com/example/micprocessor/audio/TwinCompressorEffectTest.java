package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link TwinCompressorEffect}.
 */
class TwinCompressorEffectTest {

    private TwinCompressorEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new TwinCompressorEffect();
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
        effect = new TwinCompressorEffect();
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
    }

    @Test
    @DisplayName("softThreshold=-40 changes output")
    void softThresholdMinus40ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("softThreshold", -40);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("softRatio=2.8 changes output")
    void softRatio28ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("softRatio", 2.8);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("softAttack=0.2 changes output")
    void softAttack02ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("softAttack", 0.2);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("softRelease=20 changes output")
    void softRelease20ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("softRelease", 20);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("softMakeup=0 changes output")
    void softMakeup0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("softMakeup", 0);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("hardThreshold=-40 changes output")
    void hardThresholdMinus40ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("hardThreshold", -40);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("hardRatio=20 changes output")
    void hardRatio20ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("hardRatio", 20);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("hardAttack=0.2 changes output")
    void hardAttack02ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("hardAttack", 0.2);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("hardRelease=20 changes output")
    void hardRelease20ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("hardRelease", 20);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("hardMakeup=0 changes output")
    void hardMakeup0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("hardMakeup", 0);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("wiring=1 (hard→soft) changes output")
    void wiring1HardToSoftChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("wiring", 1);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("wiring=2 (parallel) changes output")
    void wiring2ParallelChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("wiring", 2);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("phase=1 (invert soft) changes output")
    void phase1InvertSoftChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("phase", 1);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("phase=2 (invert hard) changes output")
    void phase2InvertHardChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new TwinCompressorEffect();
        effect.setParam("phase", 2);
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
        effect = new TwinCompressorEffect();
        effect.setParam("mix", 50);
        effect.process(mix50, 1024);
        float[] mix0 = input.clone();
        effect = new TwinCompressorEffect();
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
    @DisplayName("getParams contains all 13 expected keys")
    void getParamsContainsExpectedKeys() {
        Map<String, Double> params = effect.getParams();
        assertNotNull(params);
        assertTrue(params.containsKey("softThreshold"));
        assertTrue(params.containsKey("softRatio"));
        assertTrue(params.containsKey("softAttack"));
        assertTrue(params.containsKey("softRelease"));
        assertTrue(params.containsKey("softMakeup"));
        assertTrue(params.containsKey("hardThreshold"));
        assertTrue(params.containsKey("hardRatio"));
        assertTrue(params.containsKey("hardAttack"));
        assertTrue(params.containsKey("hardRelease"));
        assertTrue(params.containsKey("hardMakeup"));
        assertTrue(params.containsKey("wiring"));
        assertTrue(params.containsKey("phase"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('twincomp') returns TwinCompressorEffect")
    void effectChainCreatesTwinCompressorEffect() {
        AudioEffect e = EffectChain.createEffect("twincomp");
        assertNotNull(e);
        assertInstanceOf(TwinCompressorEffect.class, e);
    }
}
