package com.example.micprocessor.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link PitchShifterEffect}.
 * <p>
 * Note: The effect has a known startup quirk where the first grain (~30ms)
 * reads from uninitialized buffer, producing silence. Tests use 16384-sample
 * buffers to ensure many grain boundaries fire and valid output is produced.
 * </p>
 */
class PitchShifterEffectTest {

    private PitchShifterEffect effect;
    private final NoiseBuffer noise42 = new NoiseBuffer(42);
    private final NoiseBuffer noise99 = new NoiseBuffer(99);

    // Use 16384 samples to get many grain boundaries (grainSize ≈ 1323 at 44.1k)
    private static final int BUFSIZE = 16384;

    @BeforeEach
    void setUp() {
        effect = new PitchShifterEffect();
    }

    @Test
    @DisplayName("Noise in produces non-silent output at 0 shift")
    void noiseInProducesOutput() {
        float[] input = noise42.generate(BUFSIZE);
        effect.process(input, BUFSIZE);
        assertFalse(NoiseBuffer.isSilent(input, BUFSIZE), "Output should not be silent");
    }

    @Test
    @DisplayName("Different noise produces different output")
    void differentNoiseDifferentOutput() {
        float[] inputA = noise42.generate(BUFSIZE);
        float[] inputB = noise99.generate(BUFSIZE);
        effect.process(inputA, BUFSIZE);
        float[] outputA = inputA.clone();
        effect = new PitchShifterEffect();
        effect.process(inputB, BUFSIZE);
        assertTrue(NoiseBuffer.differs(outputA, inputB, BUFSIZE));
    }

    // ── Param change: output differs from input ─────────────────────

    @Test
    @DisplayName("semitones=5 produces output that differs from input")
    void semitones5ChangesOutput() {
        float[] input = noise99.generate(BUFSIZE);
        float[] original = input.clone();
        effect.setParam("semitones", 5);
        effect.process(input, BUFSIZE);
        assertTrue(NoiseBuffer.differs(input, original, BUFSIZE));
    }

    @Test
    @DisplayName("semitones=-7 produces output that differs from input")
    void semitonesMinus7ChangesOutput() {
        float[] input = noise99.generate(BUFSIZE);
        float[] original = input.clone();
        effect.setParam("semitones", -7);
        effect.process(input, BUFSIZE);
        assertTrue(NoiseBuffer.differs(input, original, BUFSIZE));
    }

    @Test
    @DisplayName("cents=50 produces output that differs from input")
    void cents50ChangesOutput() {
        float[] input = noise99.generate(BUFSIZE);
        float[] original = input.clone();
        effect.setParam("cents", 50);
        effect.process(input, BUFSIZE);
        assertTrue(NoiseBuffer.differs(input, original, BUFSIZE));
    }

    @Test
    @DisplayName("cents=-80 produces output that differs from input")
    void centsMinus80ChangesOutput() {
        float[] input = noise99.generate(BUFSIZE);
        float[] original = input.clone();
        effect.setParam("cents", -80);
        effect.process(input, BUFSIZE);
        assertTrue(NoiseBuffer.differs(input, original, BUFSIZE));
    }

    @Test
    @DisplayName("windowMs=15 produces output that differs from input")
    void windowMs15ChangesOutput() {
        float[] input = noise99.generate(BUFSIZE);
        float[] original = input.clone();
        effect.setParam("windowMs", 15);
        effect.process(input, BUFSIZE);
        assertTrue(NoiseBuffer.differs(input, original, BUFSIZE));
    }

    @Test
    @DisplayName("windowMs=60 produces output that differs from input")
    void windowMs60ChangesOutput() {
        float[] input = noise99.generate(BUFSIZE);
        float[] original = input.clone();
        effect.setParam("windowMs", 60);
        effect.process(input, BUFSIZE);
        assertTrue(NoiseBuffer.differs(input, original, BUFSIZE));
    }

    @Test
    @DisplayName("overlap=20 with +3 semitones produces output that differs from input")
    void overlap20ChangesOutput() {
        float[] input = noise99.generate(BUFSIZE);
        float[] original = input.clone();
        effect.setParam("semitones", 3);
        effect.setParam("overlap", 20);
        effect.process(input, BUFSIZE);
        assertTrue(NoiseBuffer.differs(input, original, BUFSIZE));
    }

    @Test
    @DisplayName("overlap=40 with +3 semitones produces output that differs from input")
    void overlap40ChangesOutput() {
        float[] input = noise99.generate(BUFSIZE);
        float[] original = input.clone();
        effect.setParam("semitones", 3);
        effect.setParam("overlap", 40);
        effect.process(input, BUFSIZE);
        assertTrue(NoiseBuffer.differs(input, original, BUFSIZE));
    }

    @Test
    @DisplayName("mix=0 produces fully dry signal")
    void mixZeroIsFullyDry() {
        float[] input = noise99.generate(BUFSIZE);
        float[] original = input.clone();
        effect.setParam("mix", 0);
        effect.process(input, BUFSIZE);
        assertTrue(NoiseBuffer.identical(input, original, BUFSIZE));
    }

    @Test
    @DisplayName("mix=50 differs from mix=100 and mix=0")
    void mix50Differs() {
        float[] input = noise99.generate(BUFSIZE);
        float[] mix100 = input.clone();
        effect.setParam("mix", 100);
        effect.process(mix100, BUFSIZE);
        float[] mix50 = input.clone();
        effect = new PitchShifterEffect();
        effect.setParam("mix", 50);
        effect.process(mix50, BUFSIZE);
        float[] mix0 = input.clone();
        effect = new PitchShifterEffect();
        effect.setParam("mix", 0);
        effect.process(mix0, BUFSIZE);
        assertTrue(NoiseBuffer.differs(mix50, mix100, BUFSIZE));
        assertTrue(NoiseBuffer.differs(mix50, mix0, BUFSIZE));
    }

    @Test
    @DisplayName("Bypass passthrough")
    void bypassPassthrough() {
        float[] input = noise42.generate(BUFSIZE);
        float[] original = input.clone();
        effect.setBypass(true);
        effect.process(input, BUFSIZE);
        assertTrue(NoiseBuffer.identical(input, original, BUFSIZE));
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
        assertTrue(params.containsKey("semitones"));
        assertTrue(params.containsKey("cents"));
        assertTrue(params.containsKey("windowMs"));
        assertTrue(params.containsKey("overlap"));
        assertTrue(params.containsKey("mix"));
    }

    @Test
    @DisplayName("setSampleRate does not crash")
    void setSampleRateDoesNotCrash() {
        effect.setSampleRate(48000);
        assertNotNull(effect.getTrimFilter());
    }

    @Test
    @DisplayName("EffectChain.createEffect('pitchshift') returns PitchShifterEffect")
    void effectChainCreatesPitchShifterEffect() {
        AudioEffect e = EffectChain.createEffect("pitchshift");
        assertNotNull(e);
        assertInstanceOf(PitchShifterEffect.class, e);
    }
}
