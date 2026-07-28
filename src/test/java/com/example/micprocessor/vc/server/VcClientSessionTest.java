package com.example.micprocessor.vc.server;

import com.example.micprocessor.vc.protocol.VcFrame;
import com.example.micprocessor.vc.transport.MockVcServerTransport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link VcClientSession} — triple buffering, room management,
 * mute, heartbeat, and audio frame handling.
 */
class VcClientSessionTest {

    private MockVcServerTransport transport;
    private VcClientSession session;

    @BeforeEach
    void setUp() {
        transport = new MockVcServerTransport("127.0.0.1:5000");
        session = new VcClientSession("client001", "alice", transport, 480);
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
    }

    // ── Audio frame handling ──────────────────────────────────────

    @Test
    @DisplayName("onAudioFrame stores incoming audio data")
    void onAudioFrameStoresData() {
        float[] samples = new float[480];
        for (int i = 0; i < 480; i++) {
            samples[i] = (float) (i / 480.0);
        }

        session.onAudioFrame(samples);

        // Swap to processing and verify
        session.swapToProcessing();
        float[] processing = session.getProcessingFrame();
        assertNotNull(processing);
        for (int i = 0; i < 480; i++) {
            assertEquals(samples[i], processing[i], 0.0001f);
        }
    }

    @Test
    @DisplayName("swapToProcessing moves incoming to processing and resets incoming")
    void swapToProcessingResetsIncoming() {
        float[] samples = new float[480];
        java.util.Arrays.fill(samples, 0.5f);
        session.onAudioFrame(samples);

        session.swapToProcessing();
        assertNotNull(session.getProcessingFrame());
        // Verify the processing frame has the data we wrote
        assertEquals(0.5f, session.getProcessingFrame()[0], 0.0001f);

        // Swap again — processing now holds the old incoming (all zeros, freshly allocated)
        session.swapToProcessing();
        assertNotNull(session.getProcessingFrame());
        // The new processing frame is the old incoming buffer, which was reset to zeros
        assertEquals(0.0f, session.getProcessingFrame()[0], 0.0001f);
    }

    @Test
    @DisplayName("getProcessingFrame returns null before any swap")
    void getProcessingFrameInitiallyNull() {
        assertNull(session.getProcessingFrame());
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
        // We can't wait 30 seconds in a unit test, so we test the logic:
        // Create a session, then check with timeout=0 (immediate timeout)
        assertFalse(session.isTimedOut(10_000));

        // Sleep a tiny bit and check with 0 timeout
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