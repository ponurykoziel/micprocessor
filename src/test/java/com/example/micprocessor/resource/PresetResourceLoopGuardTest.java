package com.example.micprocessor.resource;

import com.example.micprocessor.audio.EffectSnapshot;
import com.example.micprocessor.domain.Preset;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end tests for chain-effect loop detection in {@link PresetResource}.
 * <p>
 * Tests {@link PresetResource#validateNoChainLoops(List)} by creating
 * real presets in the H2 database and verifying that cycles are caught.
 * </p>
 */
@QuarkusTest
class PresetResourceLoopGuardTest {

    @Inject
    ObjectMapper objectMapper;

    @AfterEach
    @Transactional
    void tearDown() {
        Preset.deleteAll();
    }

    // ── Helpers (no @Transactional — callers must have it) ────────────

    private Preset createPresetWithChainTo(String name, String targetId) throws Exception {
        List<EffectSnapshot> chain = List.of(
            new EffectSnapshot("chain", false, 100, Map.of(),
                true, Map.of(), targetId, List.of())
        );
        String json = objectMapper.writeValueAsString(chain);
        Preset p = Preset.create(name, 1.0, false, json);
        p.persist();
        return p;
    }

    private Preset createSimplePreset(String name) throws Exception {
        List<EffectSnapshot> chain = List.of(
            new EffectSnapshot("gain", false, 100, Map.of("gainDb", 3.0),
                true, Map.of(), null, List.of())
        );
        String json = objectMapper.writeValueAsString(chain);
        Preset p = Preset.create(name, 1.0, false, json);
        p.persist();
        return p;
    }

    private List<EffectSnapshot> snapshotsOf(Preset p) throws Exception {
        return objectMapper.readValue(p.chainJson,
            new com.fasterxml.jackson.core.type.TypeReference<List<EffectSnapshot>>() {});
    }

    // ── Tests ───────────────────────────────────────────────────────

    @Test
    @DisplayName("No chain effects → passes validation")
    @Transactional
    void noChainEffectsPasses() throws Exception {
        Preset p = createSimplePreset("simple");
        List<EffectSnapshot> snapshots = snapshotsOf(p);
        assertDoesNotThrow(() -> PresetResource.validateNoChainLoops(snapshots));
    }

    @Test
    @DisplayName("Chain effect referencing a simple preset → passes")
    @Transactional
    void chainToSimplePresetPasses() throws Exception {
        Preset simple = createSimplePreset("simple");
        Preset chainer = createPresetWithChainTo("chainer", simple.id);
        List<EffectSnapshot> snapshots = snapshotsOf(chainer);
        assertDoesNotThrow(() -> PresetResource.validateNoChainLoops(snapshots));
    }

    @Test
    @DisplayName("A → B → A direct cycle → throws")
    @Transactional
    void directCycleThrows() throws Exception {
        Preset a = createPresetWithChainTo("A", "B-placeholder");
        Preset b = createPresetWithChainTo("B", a.id);

        // Update A to point to B (completing the cycle)
        List<EffectSnapshot> aChain = List.of(
            new EffectSnapshot("chain", false, 100, Map.of(),
                true, Map.of(), b.id, List.of())
        );
        a.chainJson = objectMapper.writeValueAsString(aChain);
        a.persist();

        List<EffectSnapshot> snapshots = snapshotsOf(a);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> PresetResource.validateNoChainLoops(snapshots));
        assertTrue(ex.getMessage().contains("Loop detected"),
            "Message should mention loop: " + ex.getMessage());
    }

    @Test
    @DisplayName("A → B → C → A three-way cycle → throws")
    @Transactional
    void threeWayCycleThrows() throws Exception {
        Preset a = createPresetWithChainTo("A", "placeholder");
        Preset b = createPresetWithChainTo("B", "placeholder");
        Preset c = createPresetWithChainTo("C", a.id);

        // Fix A → B, B → C
        List<EffectSnapshot> aChain = List.of(
            new EffectSnapshot("chain", false, 100, Map.of(),
                true, Map.of(), b.id, List.of())
        );
        a.chainJson = objectMapper.writeValueAsString(aChain);
        a.persist();

        List<EffectSnapshot> bChain = List.of(
            new EffectSnapshot("chain", false, 100, Map.of(),
                true, Map.of(), c.id, List.of())
        );
        b.chainJson = objectMapper.writeValueAsString(bChain);
        b.persist();

        List<EffectSnapshot> snapshots = snapshotsOf(a);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> PresetResource.validateNoChainLoops(snapshots));
        assertTrue(ex.getMessage().contains("Loop detected"),
            "Message should mention loop: " + ex.getMessage());
    }

    @Test
    @DisplayName("Self-referencing chain (A → A) → throws")
    @Transactional
    void selfReferencingThrows() throws Exception {
        Preset a = createPresetWithChainTo("A", "placeholder");
        // Update A to point to itself
        List<EffectSnapshot> aChain = List.of(
            new EffectSnapshot("chain", false, 100, Map.of(),
                true, Map.of(), a.id, List.of())
        );
        a.chainJson = objectMapper.writeValueAsString(aChain);
        a.persist();

        List<EffectSnapshot> snapshots = snapshotsOf(a);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> PresetResource.validateNoChainLoops(snapshots));
        assertTrue(ex.getMessage().contains("Loop detected"),
            "Message should mention loop: " + ex.getMessage());
    }

    @Test
    @DisplayName("A → B, B has no chain effects → passes (no cycle)")
    @Transactional
    void chainToNonChainPresetPasses() throws Exception {
        Preset b = createSimplePreset("B");
        Preset a = createPresetWithChainTo("A", b.id);
        List<EffectSnapshot> snapshots = snapshotsOf(a);
        assertDoesNotThrow(() -> PresetResource.validateNoChainLoops(snapshots));
    }

    @Test
    @DisplayName("A → B → C (no cycle, linear) → passes")
    @Transactional
    void linearChainPasses() throws Exception {
        Preset c = createSimplePreset("C");
        Preset b = createPresetWithChainTo("B", c.id);
        Preset a = createPresetWithChainTo("A", b.id);
        List<EffectSnapshot> snapshots = snapshotsOf(a);
        assertDoesNotThrow(() -> PresetResource.validateNoChainLoops(snapshots));
    }

    @Test
    @DisplayName("A → B, B → C, C → B (cycle not involving A) → throws")
    @Transactional
    void cycleDeeperInTreeThrows() throws Exception {
        Preset c = createPresetWithChainTo("C", "placeholder");
        Preset b = createPresetWithChainTo("B", c.id);

        // C → B (cycle)
        List<EffectSnapshot> cChain = List.of(
            new EffectSnapshot("chain", false, 100, Map.of(),
                true, Map.of(), b.id, List.of())
        );
        c.chainJson = objectMapper.writeValueAsString(cChain);
        c.persist();

        Preset a = createPresetWithChainTo("A", b.id);
        List<EffectSnapshot> snapshots = snapshotsOf(a);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> PresetResource.validateNoChainLoops(snapshots));
        assertTrue(ex.getMessage().contains("Loop detected"),
            "Message should mention loop: " + ex.getMessage());
    }

    @Test
    @DisplayName("Chain effect referencing nonexistent preset → passes (graceful skip)")
    @Transactional
    void chainToNonexistentPresetPasses() throws Exception {
        Preset a = createPresetWithChainTo("A", "nonexistent-id");
        List<EffectSnapshot> snapshots = snapshotsOf(a);
        assertDoesNotThrow(() -> PresetResource.validateNoChainLoops(snapshots));
    }

    @Test
    @DisplayName("Chain effect with blank presetId → passes")
    void chainWithBlankPresetIdPasses() {
        List<EffectSnapshot> snapshots = List.of(
            new EffectSnapshot("chain", false, 100, Map.of(),
                true, Map.of(), "", List.of())
        );
        assertDoesNotThrow(() -> PresetResource.validateNoChainLoops(snapshots));
    }

    @Test
    @DisplayName("Chain effect with null presetId → passes")
    void chainWithNullPresetIdPasses() {
        List<EffectSnapshot> snapshots = List.of(
            new EffectSnapshot("chain", false, 100, Map.of(),
                true, Map.of(), null, List.of())
        );
        assertDoesNotThrow(() -> PresetResource.validateNoChainLoops(snapshots));
    }

    @Test
    @DisplayName("Nested inner chain: snapshots have chain→X, X has chain→Y, Y has chain→X → throws")
    @Transactional
    void nestedInnerChainCycleThrows() throws Exception {
        // Y references X
        Preset x = createSimplePreset("X"); // placeholder, will update
        Preset y = createPresetWithChainTo("Y", x.id);

        // Update X to reference Y (cycle: X → Y → X)
        List<EffectSnapshot> xChain = List.of(
            new EffectSnapshot("chain", false, 100, Map.of(),
                true, Map.of(), y.id, List.of())
        );
        x.chainJson = objectMapper.writeValueAsString(xChain);
        x.persist();

        // Now validate snapshots that have a chain effect with innerChain containing a
        // chain effect pointing to X. The walk should go: snapshots → X (via inner chain)
        // → Y (via X's chain) → X (via Y's chain) = cycle.
        List<EffectSnapshot> snapshots = List.of(
            new EffectSnapshot("gain", false, 100, Map.of("gainDb", 3.0),
                true, Map.of(), null, List.of()),
            new EffectSnapshot("chain", false, 100, Map.of(),
                true, Map.of(), "nonexistent-outer", List.of(
                    new EffectSnapshot("gain", false, 100, Map.of("gainDb", 6.0),
                        true, Map.of(), null, List.of()),
                    new EffectSnapshot("chain", false, 100, Map.of(),
                        true, Map.of(), x.id, List.of())
                ))
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> PresetResource.validateNoChainLoops(snapshots));
        assertTrue(ex.getMessage().contains("Loop detected"),
            "Message should mention loop: " + ex.getMessage());
    }
}
