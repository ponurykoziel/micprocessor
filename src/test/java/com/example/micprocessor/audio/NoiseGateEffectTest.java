package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link NoiseGateEffect}.
 * <p>
 * The default threshold (-40 dB) is below typical noise levels, so the gate
 * stays open. Tests use a higher threshold (-10 dB) to ensure the gate engages.
 * For hold/release tests, a custom burst+silence signal is used so the gate
 * actually opens and closes.
 * </p>
 */
class NoiseGateEffectTest {

    private NoiseGateEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new NoiseGateEffect();
    }

    /** Signal: 200 samples loud (0.8), then 824 samples quiet (0.01). */
    private static float[] burstThenSilence() {
        float[] buf = new float[1024];
        for (int i = 0; i < 200; i++) buf[i] = 0.8f;
        for (int i = 200; i < 1024; i++) buf[i] = 0.01f;
        return buf;
    }

    @Test
    @DisplayName("Noise in produces non-silent, non-identical output (threshold raised to engage gate)")
    void noiseInProducesOutput() {
        effect.setParam("threshold", -10);
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.process(input, 1024);
        assertFalse(NoiseBuffer.isSilent(input, 1024));
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("Different noise produces different output")
    void differentNoiseDifferentOutput() {
        effect.setParam("threshold", -10);
        float[] inputA = noise42.generate(1024);
        float[] inputB = noise99.generate(1024);
        effect.process(inputA, 1024);
        float[] outputA = inputA.clone();
        effect = new NoiseGateEffect();
        effect.setParam("threshold", -10);
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024));
    }

    // ── Param change: output differs from input ─────────────────────

    @Test
    @DisplayName("threshold=-5 produces output that differs from input")
    void thresholdMinus5ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("threshold", -5);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("threshold=-70 with reduction=60 on burst+silence: gate stays open (below noise floor)")
    void thresholdMinus70GateStaysOpen() {
        // threshold=-70 dB is below the "silence" level of 0.01 (~-40 dB),
        // so the gate never closes. Output should equal input.
        float[] input = burstThenSilence();
        float[] original = input.clone();
        effect.setParam("threshold", -70);
        effect.setParam("reduction", 60);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.identical(input, original, 1024),
            "Gate should stay open when threshold is below signal level");
    }

    @Test
    @DisplayName("reduction=10 produces output that differs from input")
    void reduction10ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("threshold", -10);
        effect.setParam("reduction", 10);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("reduction=50 produces output that differs from input")
    void reduction50ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("threshold", -10);
        effect.setParam("reduction", 50);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("attack=20 produces output that differs from input")
    void attack20ChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("threshold", -10);
        effect.setParam("attack", 20);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("release=20 on burst+silence produces output that differs from input")
    void release20ChangesOutput() {
        float[] input = burstThenSilence();
        float[] original = input.clone();
        effect.setParam("threshold", -10);
        effect.setParam("release", 20);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("hold=200 on burst+silence produces output that differs from input")
    void hold200ChangesOutput() {
        float[] input = burstThenSilence();
        float[] original = input.clone();
        effect.setParam("threshold", -10);
        effect.setParam("hold", 200);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.differs(input, original, 1024));
    }

    @Test
    @DisplayName("mix=0 produces fully dry signal")
    void mixZeroIsFullyDry() {
        effect.setParam("threshold", -10);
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
        effect.setParam("threshold", -10);
        float[] mix100 = input.clone();
        effect.setParam("mix", 100);
        effect.process(mix100, 1024);
        float[] mix50 = input.clone();
        effect = new NoiseGateEffect();
        effect.setParam("threshold", -10);
        effect.setParam("mix", 50);
        effect.process(mix50, 1024);
        float[] mix0 = input.clone();
        effect = new NoiseGateEffect();
        effect.setParam("threshold", -10);
        effect.setParam("mix", 0);
        effect.process(mix0, 1024);
        assertTrue(NoiseBuffer.differs(mix50, mix100, 1024));
        assertTrue(NoiseBuffer.differs(mix50, mix0, 1024));
    }

    @Test
    @DisplayName("Bypass passthrough")
    void bypassPassthrough() {
        effect.setParam("threshold", -10);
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
        assertTrue(params.containsKey("reduction"));
        assertTrue(params.containsKey("attack"));
        assertTrue(params.containsKey("release"));
        assertTrue(params.containsKey("hold"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('noisegate') returns NoiseGateEffect")
    void effectChainCreatesNoiseGateEffect() {
        AudioEffect e = EffectChain.createEffect("noisegate");
        assertNotNull(e);
        assertInstanceOf(NoiseGateEffect.class, e);
    }
}
