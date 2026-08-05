package com.example.micprocessor.vc.server;

import com.example.micprocessor.vc.protocol.VcFrame;
import com.example.micprocessor.vc.transport.MockVcServerTransport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link VcClientSession} — playout buffer, room management,
 * mute, heartbeat, and audio frame handling.
 */
class VcClientSessionTest {

    private MockVcServerTransport transport;
    private VcClientSession session;

    @BeforeEach
    void setUp() {
        transport = new MockVcServerTransport("127.0.0.1:5000");
        session = new VcClientSession("client001", "alice", transport, 480, 100, 3); // predelay=3 for testability
    }

    // ── Construction ───────────────────────────────────────────────

    @Test
    @DisplayName("Constructor sets all fields correctly")
    void construction() {
        assertEquals("client001", session.getClientId());
        assertEquals("alice", session.getNickname());
        assertNotNull(session.getTransport());
        assertNull(session.getCurrentRoom());
        assertFalse(session.isMuted());
        assertTrue(session.isConnected());
        assertNotNull(session.getPlayoutBuffer());
        assertFalse(session.isPlayoutReady());
    }

    // ── Audio frame handling ──────────────────────────────────────

    @Test
    @DisplayName("onAudioFrame writes into playout buffer")
    void onAudioFrameWritesToPlayout() {
        float[] samples = new float[480];
        for (int i = 0; i < 480; i++) {
            samples[i] = (float) (i / 480.0);
        }

        session.onAudioFrame(samples);
        assertEquals(1, session.getPlayoutBuffer().available());
    }

    @Test
    @DisplayName("getNextFrame returns null before predelay threshold")
    void getNextFrameBeforePredelay() {
        // Predelay is 3 — write 2 frames, should not be ready
        session.onAudioFrame(new float[480]);
        session.onAudioFrame(new float[480]);

        assertFalse(session.isPlayoutReady());
        assertNull(session.getNextFrame());
    }

    @Test
    @DisplayName("getNextFrame returns frames after predelay threshold")
    void getNextFrameAfterPredelay() {
        float[] f1 = new float[480];
        java.util.Arrays.fill(f1, 0.1f);
        float[] f2 = new float[480];
        java.util.Arrays.fill(f2, 0.2f);
        float[] f3 = new float[480];
        java.util.Arrays.fill(f3, 0.3f);

        session.onAudioFrame(f1);
        session.onAudioFrame(f2);
        session.onAudioFrame(f3);

        assertTrue(session.isPlayoutReady());

        // First read should return f1 (oldest)
        float[] r1 = session.getNextFrame();
        assertNotNull(r1);
        assertEquals(0.1f, r1[0], 0.0001f);

        // Second read should return f2
        float[] r2 = session.getNextFrame();
        assertNotNull(r2);
        assertEquals(0.2f, r2[0], 0.0001f);
    }

    @Test
    @DisplayName("getNextFrame returns null on underrun")
    void getNextFrameUnderrun() {
        // Write exactly 3 frames to reach predelay
        session.onAudioFrame(new float[480]);
        session.onAudioFrame(new float[480]);
        session.onAudioFrame(new float[480]);

        // Read all 3
        assertNotNull(session.getNextFrame());
        assertNotNull(session.getNextFrame());
        assertNotNull(session.getNextFrame());

        // Now buffer is empty — should return null
        assertNull(session.getNextFrame());
    }

    // ── sendOutput ────────────────────────────────────────────────

    @Test
    @DisplayName("sendOutput encodes and sends an AUDIO frame via transport")
    void sendOutputSendsFrame() {
        float[] mixed = new float[480];
        java.util.Arrays.fill(mixed, 0.7f);

        session.sendOutput(mixed);

        assertEquals(1, transport.getSentFrameCount());
        byte[] sent = transport.getLastSentFrame();
        assertEquals(VcFrame.TYPE_AUDIO, VcFrame.getType(sent));
        assertEquals(0, VcFrame.extractSeqNum(sent));

        float[] samples = VcFrame.extractSamples(sent);
        for (int i = 0; i < 480; i++) {
            assertEquals(0.7f, samples[i], 0.0001f);
        }
    }

    @Test
    @DisplayName("sendOutput increments sequence number")
    void sendOutputIncrementsSeq() {
        session.sendOutput(new float[480]);
        session.sendOutput(new float[480]);
        session.sendOutput(new float[480]);

        assertEquals(3, transport.getSentFrameCount());
        assertEquals(0, VcFrame.extractSeqNum(transport.getSentFrames().get(0)));
        assertEquals(1, VcFrame.extractSeqNum(transport.getSentFrames().get(1)));
        assertEquals(2, VcFrame.extractSeqNum(transport.getSentFrames().get(2)));
    }

    // ── Room management ────────────────────────────────────────────

    @Test
    @DisplayName("joinRoom sets current room and adds participant")
    void joinRoom() {
        VcRoom room = new VcRoom("room1", "Test Room", 480);
        session.joinRoom(room);

        assertEquals(room, session.getCurrentRoom());
        assertEquals(1, room.getParticipantCount());
        assertTrue(room.getParticipants().contains(session));
    }

    @Test
    @DisplayName("leaveRoom clears current room and removes participant")
    void leaveRoom() {
        VcRoom room = new VcRoom("room1", "Test Room", 480);
        session.joinRoom(room);
        assertEquals(1, room.getParticipantCount());

        session.leaveRoom();
        assertNull(session.getCurrentRoom());
        assertEquals(0, room.getParticipantCount());
        assertFalse(room.getParticipants().contains(session));
    }

    @Test
    @DisplayName("joinRoom when already in a room leaves the old room first")
    void joinRoomSwitches() {
        VcRoom room1 = new VcRoom("room1", "Room 1", 480);
        VcRoom room2 = new VcRoom("room2", "Room 2", 480);

        session.joinRoom(room1);
        session.joinRoom(room2);

        assertEquals(room2, session.getCurrentRoom());
        assertEquals(0, room1.getParticipantCount());
        assertEquals(1, room2.getParticipantCount());
    }

    @Test
    @DisplayName("leaveRoom when not in a room is a no-op")
    void leaveRoomNoOp() {
        session.leaveRoom();
        assertNull(session.getCurrentRoom());
    }

    // ── Mute ──────────────────────────────────────────────────────

    @Test
    @DisplayName("Mute/unmute toggles the muted flag")
    void muteUnmute() {
        assertFalse(session.isMuted());
        session.setMuted(true);
        assertTrue(session.isMuted());
        session.setMuted(false);
        assertFalse(session.isMuted());
    }

    // ── Heartbeat ────────────────────────────────────────────────

    @Test
    @DisplayName("updateHeartbeat sets lastHeartbeat to ~now")
    void updateHeartbeat() {
        long before = System.currentTimeMillis();
        session.updateHeartbeat();
        long after = System.currentTimeMillis();
        assertTrue(session.getLastHeartbeat() >= before);
        assertTrue(session.getLastHeartbeat() <= after);
    }

    @Test
    @DisplayName("isTimedOut returns false for recent heartbeat")
    void notTimedOut() {
        session.updateHeartbeat();
        assertFalse(session.isTimedOut(30_000));
    }

    @Test
    @DisplayName("isTimedOut returns true for old heartbeat")
    void timedOut() throws InterruptedException {
        assertFalse(session.isTimedOut(10_000));
        Thread.sleep(10);
        assertTrue(session.isTimedOut(0));
    }

    // ── toString ──────────────────────────────────────────────────

    @Test
    @DisplayName("toString contains clientId and nickname")
    void toStringContainsIdAndName() {
        String str = session.toString();
        assertTrue(str.contains("client001"));
        assertTrue(str.contains("alice"));
        assertTrue(str.contains("none")); // no room
    }

    @Test
    @DisplayName("toString shows room when in a room")
    void toStringShowsRoom() {
        VcRoom room = new VcRoom("room42", "Room 42", 480);
        session.joinRoom(room);
        String str = session.toString();
        assertTrue(str.contains("room42"));
    }
}
