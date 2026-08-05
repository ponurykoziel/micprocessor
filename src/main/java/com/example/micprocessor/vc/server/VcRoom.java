package com.example.micprocessor.vc.server;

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
     * Perform one tick of mix-minus mixing and broadcast.
     * <p>
     * This is called by the tick scheduler every tick interval (default 10 ms).
     * Each participant's audio is pulled from their {@link VcPlayoutBuffer},
     * which smooths out bursty frame arrival.
     * </p>
     */
    public void mixAndBroadcast() {
        if (participants.isEmpty()) {
            return;
        }

        // 1. Pull one frame from each participant's playout buffer
        //    (null = not ready yet or underrun — skip in mix)
        float[][] frames = new float[participants.size()][];
        VcClientSession[] sessionArray = participants.toArray(new VcClientSession[0]);

        float[] mixSum = new float[frameSize];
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

        // Feed the full mix sum into the room meter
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

        // 2. For each participant, compute mix-minus (sum minus own frame)
        // 3. Hard clip to [-1.0, 1.0]
        // 4. Send individual mix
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

            // Hard clip
            for (int j = 0; j < frameSize; j++) {
                if (mixMinus[j] > 1.0f) mixMinus[j] = 1.0f;
                else if (mixMinus[j] < -1.0f) mixMinus[j] = -1.0f;
            }

            // Send individual mix
            try {
                p.sendOutput(mixMinus);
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

    @Override
    public String toString() {
        return "VcRoom{id='" + id + "', name='" + name + "', participants=" + participants.size() + "}";
    }
}
