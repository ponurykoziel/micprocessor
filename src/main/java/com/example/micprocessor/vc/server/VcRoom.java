package com.example.micprocessor.vc.server;

import com.example.micprocessor.audio.EffectChain;
import com.example.micprocessor.audio.MeterEngine;
import com.example.micprocessor.vc.protocol.VcFrame;

import org.jboss.logging.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side voice chat room state with mix-minus broadcast.
 * <p>
 * Each room holds a set of {@link VcClientSession} participants and performs
 * tick-based mixing using per-client {@link VcPlayoutBuffer}s:
 * </p>
 * <ol>
 *   <li>Pull one frame from each participant's playout buffer</li>
 *   <li>Sum all participants' frames (skip null/muted)</li>
 *   <li>For each participant, compute mix-minus (sum minus own frame)</li>
 *   <li>Hard clip to [-1.0, 1.0]</li>
 *   <li>Send individual mix as AUDIO frame</li>
 * </ol>
 */
public class VcRoom {

    private static final Logger LOG = Logger.getLogger(VcRoom.class);

    private final String id;
    private final String name;
    private final Set<VcClientSession> participants = ConcurrentHashMap.newKeySet();
    private final int frameSize;

    /** Per-room effect chain — same pluggable pipeline as the main audio chain. */
    private final EffectChain roomChain = new EffectChain();

    // ── Metering ────────────────────────────────────────────────────
    private final MeterEngine meter = new MeterEngine();
    private final List<Double> peakHistory = Collections.synchronizedList(new ArrayList<>());
    private static final int MAX_PEAK_HISTORY = 50; // 5 seconds at 100ms intervals
    private int meterSampleCount = 0;
    private int meterSnapshotEvery = 4800; // ~100ms at 48kHz (10 ticks × 480 samples)

    /**
     * @param id        unique room ID
     * @param name      human-readable room name
     * @param frameSize samples per frame (480 for protocol v1)
     */
    public VcRoom(String id, String name, int frameSize) {
        this.id = id;
        this.name = name;
        this.frameSize = frameSize;
        this.roomChain.setSampleRate(48000.0);
    }

    // ── Participant management ─────────────────────────────────────

    /**
     * Add a participant to this room.
     *
     * @param session the client session to add
     */
    public void addParticipant(VcClientSession session) {
        participants.add(session);
        LOG.infof("VC: %s joined room '%s' (%d participants)",
                session.getNickname(), name, participants.size());
    }

    /**
     * Remove a participant from this room.
     *
     * @param session the client session to remove
     */
    public void removeParticipant(VcClientSession session) {
        participants.remove(session);
        LOG.infof("VC: %s left room '%s' (%d participants)",
                session.getNickname(), name, participants.size());
    }

    /**
     * @return set of participant sessions
     */
    public Set<VcClientSession> getParticipants() {
        return participants;
    }

    /**
     * @return array of participant nicknames
     */
    public String[] getParticipantNames() {
        return participants.stream()
                .map(VcClientSession::getNickname)
                .toArray(String[]::new);
    }

    /**
     * @return number of participants
     */
    public int getParticipantCount() {
        return participants.size();
    }

    // ── Mix-minus broadcast ────────────────────────────────────────

    /**
     * Perform one tick of mix-minus mixing and broadcast (single-pass version).
     * <p>
     * This is the original single-pass method. When room-to-room routing is
     * active, use {@link #mixAndBroadcastWithMixSum(float[])} instead.
     * </p>
     */
    public void mixAndBroadcast() {
        if (participants.isEmpty()) {
            return;
        }

        VcClientSession[] sessionArray = participants.toArray(new VcClientSession[0]);
        float[] mixSum = new float[frameSize];
        float[][] frames = new float[sessionArray.length][];
        int activeCount = pullFrames(sessionArray, frames, mixSum);

        // Feed the full mix sum into the room meter
        feedMeter(mixSum, activeCount);

        // Broadcast mix-minus to each participant
        broadcastMixMinus(sessionArray, frames, mixSum, activeCount);
    }

    /**
     * Perform mix-minus broadcast using a pre-computed mix-sum (from the
     * two-pass tick with room-to-room routing). The mixSum already includes
     * routed audio from other rooms.
     *
     * @param mixSum pre-computed mix sum (may include routed audio)
     */
    public void mixAndBroadcastWithMixSum(float[] mixSum) {
        if (participants.isEmpty()) {
            return;
        }

        VcClientSession[] sessionArray = participants.toArray(new VcClientSession[0]);
        float[][] frames = new float[sessionArray.length][];
        int activeCount = 0;

        // Pull frames to know who contributed (for mix-minus subtraction)
        for (int i = 0; i < sessionArray.length; i++) {
            VcClientSession p = sessionArray[i];
            if (p.isMuted()) {
                frames[i] = null;
                continue;
            }
            float[] frame = p.getNextFrame();
            frames[i] = frame;
            if (frame != null) {
                activeCount++;
            }
        }

        // Feed the augmented mix sum into the room meter
        feedMeter(mixSum, activeCount);

        // Broadcast mix-minus to each participant
        broadcastMixMinus(sessionArray, frames, mixSum, activeCount);
    }

    /**
     * Pull one frame from each participant's playout buffer and accumulate
     * into the mix sum.
     *
     * @return number of active (non-null, non-muted) frames
     */
    private int pullFrames(VcClientSession[] sessionArray, float[][] frames, float[] mixSum) {
        int activeCount = 0;
        for (int i = 0; i < sessionArray.length; i++) {
            VcClientSession p = sessionArray[i];
            if (p.isMuted()) {
                frames[i] = null;
                continue;
            }
            float[] frame = p.getNextFrame();
            frames[i] = frame;
            if (frame != null) {
                for (int j = 0; j < frameSize; j++) {
                    mixSum[j] += frame[j];
                }
                activeCount++;
            }
        }
        return activeCount;
    }

    /** Feed the mix sum into the room meter and snapshot periodically. */
    private void feedMeter(float[] mixSum, int activeCount) {
        if (activeCount > 0) {
            meter.feed(mixSum, frameSize);
            meterSampleCount += frameSize;
            if (meterSampleCount >= meterSnapshotEvery) {
                meter.snapshot();
                Double peak = meter.getPeakDb();
                if (peak != null) {
                    peakHistory.add(peak);
                    while (peakHistory.size() > MAX_PEAK_HISTORY) {
                        peakHistory.remove(0);
                    }
                }
                meterSampleCount = 0;
            }
        }
    }

    /**
     * For each participant, compute mix-minus, apply room effects, clip, and send.
     */
    private void broadcastMixMinus(VcClientSession[] sessionArray, float[][] frames,
                                   float[] mixSum, int activeCount) {
        for (int i = 0; i < sessionArray.length; i++) {
            VcClientSession p = sessionArray[i];
            float[] mixMinus = new float[frameSize];

            if (activeCount > 0) {
                // Start with the full mix sum
                System.arraycopy(mixSum, 0, mixMinus, 0, frameSize);

                // Subtract this participant's own frame (if present)
                float[] ownFrame = frames[i];
                if (ownFrame != null) {
                    for (int j = 0; j < frameSize; j++) {
                        mixMinus[j] -= ownFrame[j];
                    }
                }
            }

            // Apply room effect chain (clone first — process() is in-place)
            float[] processed = java.util.Arrays.copyOf(mixMinus, frameSize);
            roomChain.process(processed, frameSize);

            // Hard clip
            for (int j = 0; j < frameSize; j++) {
                if (processed[j] > 1.0f) processed[j] = 1.0f;
                else if (processed[j] < -1.0f) processed[j] = -1.0f;
            }

            // Send individual mix
            try {
                p.sendOutput(processed);
            } catch (Exception e) {
                LOG.warnf("VC: send failure to %s in room '%s': %s",
                        p.getNickname(), name, e.getMessage());
            }
        }
    }

    // ── Metering accessors ──────────────────────────────────────────

    /** Last latched peak in dBFS, or null if no data. */
    public Double getPeakDb() {
        return meter.getPeakDb();
    }

    /** Ring buffer of last 50 peak values (5 seconds at 100ms intervals). */
    public List<Double> getPeakHistory() {
        synchronized (peakHistory) {
            return new ArrayList<>(peakHistory);
        }
    }

    // ── Identity ───────────────────────────────────────────────────

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    /** @return the per-room effect chain */
    public EffectChain getRoomChain() {
        return roomChain;
    }

    @Override
    public String toString() {
        return "VcRoom{id='" + id + "', name='" + name + "', participants=" + participants.size() + "}";
    }
}
