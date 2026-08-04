package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link PhaseInverterEffect}.
 */
class PhaseInverterEffectTest {

    private PhaseInverterEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new PhaseInverterEffect();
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
    @DisplayName("Output is exact -1× input at mix=100")
    void outputIsExactNegation() {
        float[] input = noise42.generate(1024);
        float[] expected = new float[1024];
        for (int i = 0; i < 1024; i++) expected[i] = -input[i];
        effect.process(input, 1024);
        // Trim filter may add tiny difference, so use a small tolerance
        for (int i = 0; i < 1024; i++) {
            assertEquals(expected[i], input[i], 1e-6f, "Sample " + i + " should be negated");
        }
    }

    @Test
    @DisplayName("Different noise produces different output")
    void differentNoiseDifferentOutput() {
        float[] inputA = noise42.generate(1024);
        float[] inputB = noise99.generate(1024);
        effect.process(inputA, 1024);
        float[] outputA = inputA.clone();
        effect = new PhaseInverterEffect();
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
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
    @DisplayName("mix=50 produces silence (dry + inverted cancel)")
    void mix50ProducesSilence() {
        float[] input = noise99.generate(1024);
        effect.setParam("mix", 50);
        effect.process(input, 1024);
        // mix=50: output = 0.5*dry + 0.5*(-dry) = 0
        assertTrue(NoiseBuffer.isSilent(input, 1024), "mix=50 should cancel to silence");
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
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('phaseinvert') returns PhaseInverterEffect")
    void effectChainCreatesPhaseInverterEffect() {
        AudioEffect e = EffectChain.createEffect("phaseinvert");
        assertNotNull(e);
        assertInstanceOf(PhaseInverterEffect.class, e);
    }
}
