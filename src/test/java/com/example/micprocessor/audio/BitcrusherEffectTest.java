package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link BitcrusherEffect}.
 */
class BitcrusherEffectTest {

    private BitcrusherEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new BitcrusherEffect();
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
        effect = new BitcrusherEffect();
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
    }

    // ── Param change: mix=100 for full wet, compare against input ───

    @Test
    @DisplayName("bits=4 produces output that differs from input")
    void bits4ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("bits", 4);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("bits=14 produces output that differs from input")
    void bits14ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("bits", 14);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("rate=1000 produces output that differs from input")
    void rate1000ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("rate", 1000);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("rate=22050 produces output that differs from input")
    void rate22050ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("mix", 100);
        effect.setParam("rate", 22050);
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
        effect = new BitcrusherEffect();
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
        assertTrue(params.containsKey("bits"));
        assertTrue(params.containsKey("rate"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('bitcrusher') returns BitcrusherEffect")
    void effectChainCreatesBitcrusherEffect() {
        AudioEffect e = EffectChain.createEffect("bitcrusher");
        assertNotNull(e);
        assertInstanceOf(BitcrusherEffect.class, e);
    }
}
