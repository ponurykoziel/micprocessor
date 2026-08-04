package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ChorusEffect}.
 */
class ChorusEffectTest {

    private ChorusEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new ChorusEffect();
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
        effect = new ChorusEffect();
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
    }

    // ── Param change: output differs from input ─────────────────────

    @Test
    @DisplayName("rate=4 produces output that differs from input")
    void rate4ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("rate", 4);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("rate=0.2 produces output that differs from input")
    void rate02ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("rate", 0.2);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("depth=10 produces output that differs from input")
    void depth10ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("depth", 10);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("depth=100 produces output that differs from input")
    void depth100ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("depth", 100);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("delay=2 produces output that differs from input")
    void delay2ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("delay", 2);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("delay=18 produces output that differs from input")
    void delay18ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("delay", 18);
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
    @DisplayName("voices=1 produces output that differs from input")
    void voices1ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("voices", 1);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("voices=15 produces output that differs from input")
    void voices15ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("voices", 15);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("spread=0 produces output that differs from input")
    void spread0ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("spread", 0);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("spread=100 produces output that differs from input")
    void spread100ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("spread", 100);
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
    @DisplayName("mix=100 differs from mix=50")
    void mix100DiffersFromMix50() {
        float[] input = noise99.generate(1024);
        float[] mix50 = input.clone();
        effect.process(mix50, 1024);
        float[] mix100 = input.clone();
        effect = new ChorusEffect();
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
        assertTrue(params.containsKey("rate"));
        assertTrue(params.containsKey("depth"));
        assertTrue(params.containsKey("delay"));
        assertTrue(params.containsKey("feedback"));
        assertTrue(params.containsKey("voices"));
        assertTrue(params.containsKey("spread"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('chorus') returns ChorusEffect")
    void effectChainCreatesChorusEffect() {
        AudioEffect e = EffectChain.createEffect("chorus");
        assertNotNull(e);
        assertInstanceOf(ChorusEffect.class, e);
    }
}
