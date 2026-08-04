package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link RingModulatorEffect}.
 */
class RingModulatorEffectTest {

    private RingModulatorEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new RingModulatorEffect();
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
        effect = new RingModulatorEffect();
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
    }

    @Test
    @DisplayName("frequency=50 changes output")
    void frequency50ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new RingModulatorEffect();
        effect.setParam("frequency", 50);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("frequency=2000 changes output")
    void frequency2000ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new RingModulatorEffect();
        effect.setParam("frequency", 2000);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("waveform=1 (triangle) changes output")
    void waveform1TriangleChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new RingModulatorEffect();
        effect.setParam("waveform", 1);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("waveform=2 (square) changes output")
    void waveform2SquareChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new RingModulatorEffect();
        effect.setParam("waveform", 2);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("waveform=3 (sawtooth) changes output")
    void waveform3SawtoothChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new RingModulatorEffect();
        effect.setParam("waveform", 3);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024));
    }

    @Test
    @DisplayName("depth=0 produces fully dry signal (no modulation)")
    void depth0IsFullyDry() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("depth", 0);
        effect.process(input, 1024);
        // depth=0 means carrier=1.0, so wet = dry * 1.0 = dry
        // mix=50 means output = 0.5*dry + 0.5*dry = dry
        assertTrue(NoiseBuffer.identical(input, original, 1024));
    }

    @Test
    @DisplayName("depth=50 changes output")
    void depth50ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);
        effect = new RingModulatorEffect();
        effect.setParam("depth", 50);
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
    @DisplayName("mix=100 differs from mix=50")
    void mix100DiffersFromMix50() {
        float[] input = noise99.generate(1024);
        float[] mix50 = input.clone();
        effect.process(mix50, 1024);
        float[] mix100 = input.clone();
        effect = new RingModulatorEffect();
        effect.setParam("mix", 100);
        effect.process(mix100, 1024);
        assertTrue(NoiseBuffer.differs(mix50, mix100, 1024));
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
        assertTrue(params.containsKey("frequency"));
        assertTrue(params.containsKey("waveform"));
        assertTrue(params.containsKey("depth"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('ringmod') returns RingModulatorEffect")
    void effectChainCreatesRingModulatorEffect() {
        AudioEffect e = EffectChain.createEffect("ringmod");
        assertNotNull(e);
        assertInstanceOf(RingModulatorEffect.class, e);
    }
}
