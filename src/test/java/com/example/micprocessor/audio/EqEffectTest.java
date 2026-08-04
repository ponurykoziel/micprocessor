package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link EqEffect}.
 */
class EqEffectTest {

    private EqEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    @BeforeEach
    void setUp() {
        effect = new EqEffect();
    }

    // ── Test A ──────────────────────────────────────────────────────

    @Test
    @DisplayName("Noise in produces non-silent output at flat EQ")
    void noiseInProducesOutput() {
        float[] input = noise42.generate(1024);
        effect.process(input, 1024);
        assertFalse(NoiseBuffer.isSilent(input, 1024), "Output should not be silent");
    }

    // ── Test B ──────────────────────────────────────────────────────

    @Test
    @DisplayName("Different noise produces different output")
    void differentNoiseDifferentOutput() {
        float[] inputA = noise42.generate(1024);
        float[] inputB = noise99.generate(1024);
        effect.process(inputA, 1024);
        float[] outputA = inputA.clone();
        effect = new EqEffect();
        effect.process(inputB, 1024);
        assertTrue(NoiseBuffer.differs(outputA, inputB, 1024), "Different inputs should produce different outputs");
    }

    // ── Test C: param change detection ──────────────────────────────

    @Test
    @DisplayName("Boost 1 kHz changes output")
    void boost1kHzChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new EqEffect();
        effect.setParam("gain-1000", 12);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024), "Boost 1kHz should change output");
    }

    @Test
    @DisplayName("Cut 60 Hz changes output")
    void cut60HzChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new EqEffect();
        effect.setParam("gain-60", -12);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024), "Cut 60Hz should change output");
    }

    @Test
    @DisplayName("Narrow Q at 4 kHz changes output")
    void narrowQAt4kHzChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new EqEffect();
        effect.setParam("q-4000", 0.2);
        effect.setParam("gain-4000", 12);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024), "Narrow Q boost should change output");
    }

    @Test
    @DisplayName("Wide Q at 500 Hz changes output")
    void wideQAt500HzChangesOutput() {
        float[] input = noise99.generate(1024);
        float[] baseline = input.clone();
        effect.process(baseline, 1024);

        effect = new EqEffect();
        effect.setParam("q-500", 10);
        effect.setParam("gain-500", 6);
        float[] changed = input.clone();
        effect.process(changed, 1024);
        assertTrue(NoiseBuffer.differs(baseline, changed, 1024), "Wide Q boost should change output");
    }

    @Test
    @DisplayName("mix=0 produces fully dry signal")
    void mixZeroIsFullyDry() {
        float[] input = noise99.generate(1024);
        float[] original = input.clone();
        effect.setParam("gain-1000", 12);
        effect.setParam("mix", 0);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.identical(input, original, 1024), "mix=0 should pass through unchanged");
    }

    @Test
    @DisplayName("mix=50 differs from mix=100 and mix=0")
    void mix50Differs() {
        float[] input = noise99.generate(1024);
        effect.setParam("gain-1000", 12);

        float[] mix100 = input.clone();
        effect.setParam("mix", 100);
        effect.process(mix100, 1024);

        float[] mix50 = input.clone();
        effect = new EqEffect();
        effect.setParam("gain-1000", 12);
        effect.setParam("mix", 50);
        effect.process(mix50, 1024);

        float[] mix0 = input.clone();
        effect = new EqEffect();
        effect.setParam("gain-1000", 12);
        effect.setParam("mix", 0);
        effect.process(mix0, 1024);

        assertTrue(NoiseBuffer.differs(mix50, mix100, 1024), "mix=50 should differ from mix=100");
        assertTrue(NoiseBuffer.differs(mix50, mix0, 1024), "mix=50 should differ from mix=0");
    }

    // ── Boilerplate ─────────────────────────────────────────────────

    @Test
    @DisplayName("Bypass passthrough")
    void bypassPassthrough() {
        float[] input = noise42.generate(1024);
        float[] original = input.clone();
        effect.setParam("gain-1000", 12);
        effect.setBypass(true);
        effect.process(input, 1024);
        assertTrue(NoiseBuffer.identical(input, original, 1024), "Bypassed effect should not modify buffer");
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
        assertTrue(params.containsKey("gain-60"));
        assertTrue(params.containsKey("q-60"));
        assertTrue(params.containsKey("gain-12000"));
        assertTrue(params.containsKey("q-12000"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('eq') returns EqEffect")
    void effectChainCreatesEqEffect() {
        AudioEffect e = EffectChain.createEffect("eq");
        assertNotNull(e);
        assertInstanceOf(EqEffect.class, e);
    }
}
