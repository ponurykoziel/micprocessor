package com.example.micprocessor.vc.server;

import com.example.micprocessor.vc.protocol.VcFrame;
import com.example.micprocessor.vc.transport.MockVcServerTransport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link VcRoom} — participant management, mix-minus mixing,
 * hard clipping, and broadcast.
 * <p>
 * Note: {@link VcRoom#mixAndBroadcast()} calls {@link VcClientSession#swapToProcessing()}
 * internally at the start of each tick. Tests must NOT call swapToProcessing() manually
 * before calling mixAndBroadcast() — just feed audio via onAudioFrame() and let
 * mixAndBroadcast() do the swap.
 * </p>
 */
class VcRoomTest {

    private VcRoom room;

    @BeforeEach
    void setUp() {
        room = new VcRoom("room1", "Test Room", 480);
    }

    // ── Construction ───────────────────────────────────────────────

    @Test
    @DisplayName("Constructor sets id and name")
    void construction() {
        assertEquals("room1", room.getId());
        assertEquals("Test Room", room.getName());
        assertEquals(0, room.getParticipantCount());
        assertTrue(room.getParticipants().isEmpty());
    }

    // ── Participant management ────────────────────────────────────

    @Test
    @DisplayName("addParticipant increases count")
    void addParticipant() {
        VcClientSession s1 = createSession("c1", "alice");
        room.addParticipant(s1);
        assertEquals(1, room.getParticipantCount());
        assertTrue(room.getParticipants().contains(s1));
    }

    @Test
    @DisplayName("removeParticipant decreases count")
    void removeParticipant() {
        VcClientSession s1 = createSession("c1", "alice");
        VcClientSession s2 = createSession("c2", "bob");
        room.addParticipant(s1);
        room.addParticipant(s2);
        assertEquals(2, room.getParticipantCount());

        room.removeParticipant(s1);
        assertEquals(1, room.getParticipantCount());
        assertFalse(room.getParticipants().contains(s1));
        assertTrue(room.getParticipants().contains(s2));
    }

    @Test
    @DisplayName("getParticipantNames returns all nicknames")
    void getParticipantNames() {
        VcClientSession s1 = createSession("c1", "alice");
        VcClientSession s2 = createSession("c2", "bob");
        room.addParticipant(s1);
        room.addParticipant(s2);

        String[] names = room.getParticipantNames();
        assertEquals(2, names.length);
        assertTrue(java.util.Arrays.asList(names).contains("alice"));
        assertTrue(java.util.Arrays.asList(names).contains("bob"));
    }

    // ── Mix-minus broadcast ───────────────────────────────────────

    @Test
    @DisplayName("mixAndBroadcast with no participants is a no-op")
    void mixAndBroadcastEmpty() {
        // Should not throw
        room.mixAndBroadcast();
    }

    @Test
    @DisplayName("Single participant receives silence (mix-minus of only themselves)")
    void singleParticipantReceivesSilence() {
        VcClientSession s1 = createSession("c1", "alice");
        room.addParticipant(s1);

        // Feed audio — mixAndBroadcast will swap internally
        float[] audio = new float[480];
        java.util.Arrays.fill(audio, 0.5f);
        s1.onAudioFrame(audio);

        room.mixAndBroadcast();

        // s1 should receive one AUDIO frame (mix-minus = sum - own = 0)
        MockVcServerTransport mt = (MockVcServerTransport) s1.getTransport();
        assertEquals(1, mt.getSentFrameCount());
        byte[] sent = mt.getLastSentFrame();
        assertEquals(VcFrame.TYPE_AUDIO, VcFrame.getType(sent));

        float[] mixed = VcFrame.extractSamples(sent);
        // Mix-minus of a single participant = 0 (their own frame subtracted)
        for (int i = 0; i < 480; i++) {
            assertEquals(0.0f, mixed[i], 0.0001f, "sample " + i);
        }
    }

    @Test
    @DisplayName("Two participants each receive the other's audio (mix-minus)")
    void twoParticipantsMixMinus() {
        VcClientSession s1 = createSession("c1", "alice");
        VcClientSession s2 = createSession("c2", "bob");
        room.addParticipant(s1);
        room.addParticipant(s2);

        // Alice sends 0.3 amplitude, Bob sends 0.6 amplitude
        float[] aliceAudio = new float[480];
        java.util.Arrays.fill(aliceAudio, 0.3f);
        float[] bobAudio = new float[480];
        java.util.Arrays.fill(bobAudio, 0.6f);

        s1.onAudioFrame(aliceAudio);
        s2.onAudioFrame(bobAudio);

        // mixAndBroadcast swaps internally — do NOT call swapToProcessing() here
        room.mixAndBroadcast();

        // Alice should receive Bob's audio (0.6)
        MockVcServerTransport mt1 = (MockVcServerTransport) s1.getTransport();
        assertEquals(1, mt1.getSentFrameCount());
        float[] aliceReceived = VcFrame.extractSamples(mt1.getLastSentFrame());
        for (int i = 0; i < 480; i++) {
            assertEquals(0.6f, aliceReceived[i], 0.0001f, "alice sample " + i);
        }

        // Bob should receive Alice's audio (0.3)
        MockVcServerTransport mt2 = (MockVcServerTransport) s2.getTransport();
        assertEquals(1, mt2.getSentFrameCount());
        float[] bobReceived = VcFrame.extractSamples(mt2.getLastSentFrame());
        for (int i = 0; i < 480; i++) {
            assertEquals(0.3f, bobReceived[i], 0.0001f, "bob sample " + i);
        }
    }

    @Test
    @DisplayName("Muted participant's audio is excluded from mix")
    void mutedParticipantExcluded() {
        VcClientSession s1 = createSession("c1", "alice");
        VcClientSession s2 = createSession("c2", "bob");
        s2.setMuted(true);

        room.addParticipant(s1);
        room.addParticipant(s2);

        float[] aliceAudio = new float[480];
        java.util.Arrays.fill(aliceAudio, 0.3f);
        float[] bobAudio = new float[480];
        java.util.Arrays.fill(bobAudio, 0.6f);

        s1.onAudioFrame(aliceAudio);
        s2.onAudioFrame(bobAudio);

        room.mixAndBroadcast();

        // Alice should receive silence (Bob is muted, mix-minus = 0)
        MockVcServerTransport mt1 = (MockVcServerTransport) s1.getTransport();
        float[] aliceReceived = VcFrame.extractSamples(mt1.getLastSentFrame());
        for (int i = 0; i < 480; i++) {
            assertEquals(0.0f, aliceReceived[i], 0.0001f);
        }

        // Bob should receive Alice's audio (0.3) — Bob is muted but still receives
        MockVcServerTransport mt2 = (MockVcServerTransport) s2.getTransport();
        float[] bobReceived = VcFrame.extractSamples(mt2.getLastSentFrame());
        for (int i = 0; i < 480; i++) {
            assertEquals(0.3f, bobReceived[i], 0.0001f);
        }
    }

    @Test
    @DisplayName("Hard clipping prevents values above 1.0")
    void hardClipping() {
        VcClientSession s1 = createSession("c1", "alice");
        VcClientSession s2 = createSession("c2", "bob");
        VcClientSession s3 = createSession("c3", "carol");

        room.addParticipant(s1);
        room.addParticipant(s2);
        room.addParticipant(s3);

        // 3 participants each at 0.6: sum=1.8, mix-minus = 1.8 - 0.6 = 1.2 → clip to 1.0
        float[] audio = new float[480];
        java.util.Arrays.fill(audio, 0.6f);

        s1.onAudioFrame(audio);
        s2.onAudioFrame(audio);
        s3.onAudioFrame(audio);

        room.mixAndBroadcast();

        // Each participant should receive 1.2 clipped to 1.0
        for (VcClientSession s : new VcClientSession[]{s1, s2, s3}) {
            MockVcServerTransport mt = (MockVcServerTransport) s.getTransport();
            float[] received = VcFrame.extractSamples(mt.getLastSentFrame());
            for (int i = 0; i < 480; i++) {
                assertEquals(1.0f, received[i], 0.0001f, "clipped sample " + i);
            }
        }
    }

    @Test
    @DisplayName("Hard clipping prevents values below -1.0")
    void hardClippingNegative() {
        VcClientSession s1 = createSession("c1", "alice");
        VcClientSession s2 = createSession("c2", "bob");
        VcClientSession s3 = createSession("c3", "carol");

        room.addParticipant(s1);
        room.addParticipant(s2);
        room.addParticipant(s3);

        float[] audio = new float[480];
        java.util.Arrays.fill(audio, -0.6f);

        s1.onAudioFrame(audio);
        s2.onAudioFrame(audio);
        s3.onAudioFrame(audio);

        room.mixAndBroadcast();

        // mix-minus = -1.8 - (-0.6) = -1.2 → clip to -1.0
        for (VcClientSession s : new VcClientSession[]{s1, s2, s3}) {
            MockVcServerTransport mt = (MockVcServerTransport) s.getTransport();
            float[] received = VcFrame.extractSamples(mt.getLastSentFrame());
            for (int i = 0; i < 480; i++) {
                assertEquals(-1.0f, received[i], 0.0001f, "clipped negative sample " + i);
            }
        }
    }

    @Test
    @DisplayName("Participant with no audio frame (null processing frame) is skipped in mix")
    void nullProcessingFrameSkipped() {
        VcClientSession s1 = createSession("c1", "alice");
        VcClientSession s2 = createSession("c2", "bob");

        room.addParticipant(s1);
        room.addParticipant(s2);

        // Only Alice sends audio, Bob sends nothing
        float[] aliceAudio = new float[480];
        java.util.Arrays.fill(aliceAudio, 0.4f);
        s1.onAudioFrame(aliceAudio);
        // Bob: no onAudioFrame call — his incomingFrame is all zeros

        room.mixAndBroadcast();

        // Alice should receive silence (Bob has no audio — all zeros)
        MockVcServerTransport mt1 = (MockVcServerTransport) s1.getTransport();
        float[] aliceReceived = VcFrame.extractSamples(mt1.getLastSentFrame());
        for (int i = 0; i < 480; i++) {
            assertEquals(0.0f, aliceReceived[i], 0.0001f);
        }

        // Bob should receive Alice's audio (0.4)
        MockVcServerTransport mt2 = (MockVcServerTransport) s2.getTransport();
        float[] bobReceived = VcFrame.extractSamples(mt2.getLastSentFrame());
        for (int i = 0; i < 480; i++) {
            assertEquals(0.4f, bobReceived[i], 0.0001f);
        }
    }

    // ── toString ──────────────────────────────────────────────────

    @Test
    @DisplayName("toString contains id and name")
    void toStringContainsIdAndName() {
        String str = room.toString();
        assertTrue(str.contains("room1"));
        assertTrue(str.contains("Test Room"));
    }

    // ── Helper ────────────────────────────────────────────────────

    private VcClientSession createSession(String id, String nickname) {
        return new VcClientSession(id, nickname, new MockVcServerTransport("127.0.0.1:" + id.hashCode()), 480);
    }
}