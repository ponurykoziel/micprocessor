package com.example.micprocessor.resource;

import com.example.micprocessor.audio.AudioPipeline;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;

import java.util.LinkedHashMap;
import java.util.Map;

@Path("/api/audio")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"user", "admin"})
public class AudioPipelineResource {

    private static final Logger LOG = Logger.getLogger(AudioPipelineResource.class);

    @Inject
    AudioPipeline pipeline;

    @GET
    @Path("/devices")
    public Response devices() {
        var inputs = pipeline.listInputDevices();
        var outputs = pipeline.listOutputDevices();
        return Response.ok(Map.of("inputs", inputs, "outputs", outputs)).build();
    }

    @POST
    @Path("/start")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response start(@FormParam("inputName") String inputName,
                          @FormParam("outputName") String outputName) {
        if (pipeline.isRunning()) {
            return Response.ok(Map.of("status", "already-running")).build();
        }
        pipeline.start(inputName, outputName);
        return Response.ok(Map.of("status", "started")).build();
    }

    @POST
    @Path("/stop")
    public Response stop() {
        pipeline.stop();
        return Response.ok(Map.of("status", "stopped")).build();
    }

    @POST
    @Path("/volume")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response setVolume(@FormParam("value") double value) {
        pipeline.setVolume(value / 100.0);
        return Response.ok(Map.of("volume", pipeline.getVolume())).build();
    }

    @POST
    @Path("/mute")
    public Response toggleMute(@FormParam("muted") boolean muted) {
        pipeline.setMuted(muted);
        return Response.ok(Map.of("muted", pipeline.isMuted())).build();
    }

    // ── Effect endpoints ────────────────────────────────────────────

    @POST
    @Path("/effects/{id}")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response setEffectParams(@PathParam("id") int effectId,
                                   @FormParam("gainDb") Double gainDb,
                                   @FormParam("drive") Double drive,
                                   @FormParam("tone") Double tone,
                                   @FormParam("level") Double level,
                                   @FormParam("mode") String mode,
                                   @FormParam("threshold") Double threshold,
                                   @FormParam("ratio") Double ratio,
                                   @FormParam("attack") Double attack,
                                   @FormParam("release") Double release,
                                   @FormParam("makeup") Double makeup,
                                   @FormParam("time") Double time,
                                   @FormParam("feedback") Double feedback,
                                   @FormParam("mix") Double mix,
                                   // EQ band params: gain-60, q-60, gain-200, q-200, etc.
                                   @FormParam("gain-60") Double gain60,
                                   @FormParam("q-60") Double q60,
                                   @FormParam("gain-200") Double gain200,
                                   @FormParam("q-200") Double q200,
                                   @FormParam("gain-500") Double gain500,
                                   @FormParam("q-500") Double q500,
                                   @FormParam("gain-1000") Double gain1000,
                                   @FormParam("q-1000") Double q1000,
                                   @FormParam("gain-2000") Double gain2000,
                                   @FormParam("q-2000") Double q2000,
                                   @FormParam("gain-4000") Double gain4000,
                                   @FormParam("q-4000") Double q4000,
                                   @FormParam("gain-8000") Double gain8000,
                                   @FormParam("q-8000") Double q8000,
                                   @FormParam("gain-12000") Double gain12000,
                                   @FormParam("q-12000") Double q12000) {
        if (gainDb != null) pipeline.setEffectParam(effectId, "gainDb", gainDb);
        if (drive != null) pipeline.setEffectParam(effectId, "drive", drive);
        if (tone != null) pipeline.setEffectParam(effectId, "tone", tone);
        if (level != null) pipeline.setEffectParam(effectId, "level", level);
        if (mode != null) pipeline.setEffectParam(effectId, "mode", modeIndex(mode));
        if (threshold != null) pipeline.setEffectParam(effectId, "threshold", threshold);
        if (ratio != null) pipeline.setEffectParam(effectId, "ratio", ratio);
        if (attack != null) pipeline.setEffectParam(effectId, "attack", attack);
        if (release != null) pipeline.setEffectParam(effectId, "release", release);
        if (makeup != null) pipeline.setEffectParam(effectId, "makeup", makeup);
        if (time != null) pipeline.setEffectParam(effectId, "time", time);
        if (feedback != null) pipeline.setEffectParam(effectId, "feedback", feedback);
        if (mix != null) pipeline.setEffectParam(effectId, "mix", mix);
        // EQ bands
        if (gain60 != null) pipeline.setEffectParam(effectId, "gain-60", gain60);
        if (q60 != null) pipeline.setEffectParam(effectId, "q-60", q60);
        if (gain200 != null) pipeline.setEffectParam(effectId, "gain-200", gain200);
        if (q200 != null) pipeline.setEffectParam(effectId, "q-200", q200);
        if (gain500 != null) pipeline.setEffectParam(effectId, "gain-500", gain500);
        if (q500 != null) pipeline.setEffectParam(effectId, "q-500", q500);
        if (gain1000 != null) pipeline.setEffectParam(effectId, "gain-1000", gain1000);
        if (q1000 != null) pipeline.setEffectParam(effectId, "q-1000", q1000);
        if (gain2000 != null) pipeline.setEffectParam(effectId, "gain-2000", gain2000);
        if (q2000 != null) pipeline.setEffectParam(effectId, "q-2000", q2000);
        if (gain4000 != null) pipeline.setEffectParam(effectId, "gain-4000", gain4000);
        if (q4000 != null) pipeline.setEffectParam(effectId, "q-4000", q4000);
        if (gain8000 != null) pipeline.setEffectParam(effectId, "gain-8000", gain8000);
        if (q8000 != null) pipeline.setEffectParam(effectId, "q-8000", q8000);
        if (gain12000 != null) pipeline.setEffectParam(effectId, "gain-12000", gain12000);
        if (q12000 != null) pipeline.setEffectParam(effectId, "q-12000", q12000);
        return Response.ok(Map.of("status", "ok")).build();
    }

    @POST
    @Path("/effects/{id}/bypass")
    public Response setEffectBypass(@PathParam("id") int effectId,
                                   @FormParam("bypass") boolean bypass) {
        pipeline.setEffectBypass(effectId, bypass);
        return Response.ok(Map.of("effectId", effectId, "bypassed", bypass)).build();
    }

    private static double modeIndex(String mode) {
        if (mode == null) return 0;
        return switch (mode) {
            case "soft" -> 0;
            case "hard" -> 1;
            case "fold" -> 2;
            case "tube" -> 3;
            case "fuzz" -> 4;
            default -> 1;
        };
    }

    @GET
    @Path("/status")
    public Response status() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("running", pipeline.isRunning());
        status.put("volume", pipeline.getVolume());
        status.put("muted", pipeline.isMuted());
        status.put("inputName", pipeline.getCurrentInputName() != null ? pipeline.getCurrentInputName() : "default");
        status.put("outputName", pipeline.getCurrentOutputName() != null ? pipeline.getCurrentOutputName() : "default");
        status.put("format", pipeline.getFormatDescription() != null ? pipeline.getFormatDescription() : "—");
        status.put("inputPeakDb", pipeline.getInputPeakDb());
        status.put("inputRmsDb", pipeline.getInputRmsDb());
        status.put("outputPeakDb", pipeline.getOutputPeakDb());
        status.put("outputRmsDb", pipeline.getOutputRmsDb());
        status.put("effects", pipeline.getEffectStates());
        return Response.ok(status).build();
    }
}
