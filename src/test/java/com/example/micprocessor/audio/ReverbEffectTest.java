package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ReverbEffect}.
 */
class ReverbEffectTest {

    private ReverbEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new ReverbEffect();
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
        effect = new ReverbEffect();
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
    }

    // ── Param change: mix=100 for full wet, compare against input ───

    @Test
    @DisplayName("size=0 produces output that differs from input")
    void size0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("size", 0);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("size=100 produces output that differs from input")
    void size100ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("size", 100);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("decay=0 produces output that differs from input")
    void decay0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("decay", 0);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("decay=90 produces output that differs from input")
    void decay90ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("decay", 90);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("damping=0 produces output that differs from input")
    void damping0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("damping", 0);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("damping=100 produces output that differs from input")
    void damping100ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("damping", 100);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("width=0 produces output that differs from input")
    void width0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("width", 0);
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
        effect = new ReverbEffect();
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
        assertTrue(params.containsKey("size"));
        assertTrue(params.containsKey("decay"));
        assertTrue(params.containsKey("damping"));
        assertTrue(params.containsKey("width"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('reverb') returns ReverbEffect")
    void effectChainCreatesReverbEffect() {
        AudioEffect e = EffectChain.createEffect("reverb");
        assertNotNull(e);
        assertInstanceOf(ReverbEffect.class, e);
    }
}
