package com.example.micprocessor.resource;

import com.example.micprocessor.audio.AudioPipeline;
import com.example.micprocessor.audio.EffectChain;
import com.example.micprocessor.audio.TrimFilter;
import com.example.micprocessor.service.LogService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.*;

@Path("/api/audio")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"user", "admin"})
public class AudioPipelineResource {

    @Inject
    AudioPipeline pipeline;

    @Inject
    LogService logService;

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

    // ── Chain manipulation ──────────────────────────────────────────

    @POST
    @Path("/chain/add")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response addEffect(@FormParam("type") String type) {
        EffectChain chain = pipeline.getChain();
        if (chain == null) {
            return Response.status(400).entity(Map.of("error", "No chain available")).build();
        }
        try {
            var entry = chain.add(type, EffectChain.createEffect(type));
            return Response.ok(Map.of("id", entry.id(), "type", entry.type())).build();
        } catch (IllegalArgumentException e) {
            return Response.status(400).entity(Map.of("error", e.getMessage())).build();
        }
    }

    @POST
    @Path("/chain/remove")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response removeEffect(@FormParam("id") int id) {
        EffectChain chain = pipeline.getChain();
        if (chain == null) {
            return Response.status(400).entity(Map.of("error", "No chain available")).build();
        }
        boolean removed = chain.remove(id);
        return Response.ok(Map.of("removed", removed)).build();
    }

    @POST
    @Path("/chain/reorder")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response reorderChain(List<Integer> ids) {
        EffectChain chain = pipeline.getChain();
        if (chain == null) {
            return Response.status(400).entity(Map.of("error", "No chain available")).build();
        }
        chain.reorder(ids);
        return Response.ok(Map.of("status", "ok")).build();
    }

    @GET
    @Path("/chain")
    public Response getChain() {
        EffectChain chain = pipeline.getChain();
        if (chain == null) {
            return Response.ok(List.of()).build();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (EffectChain.Entry e : chain.getEntries()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.id());
            m.put("type", e.type());
            m.put("bypassed", e.effect().isBypassed());
            m.put("mix", e.effect().getMix());
            m.put("params", e.effect().getParams());
            TrimFilter trim = e.effect().getTrimFilter();
            if (trim != null) {
                m.put("trimBypassed", trim.isBypassed());
                m.put("trimParams", trim.getParams());
            } else {
                m.put("trimBypassed", true);
                m.put("trimParams", Map.of("lowCutFreq", 20.0, "highCutFreq", 20000.0));
            }
            result.add(m);
        }
        return Response.ok(result).build();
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
                                   @FormParam("reduction") Double reduction,
                                   @FormParam("hold") Double hold,
                                   @FormParam("rate") Double rate,
                                   @FormParam("depth") Double depth,
                                   @FormParam("stages") Double stages,
                                   @FormParam("size") Double size,
                                   @FormParam("decay") Double decay,
                                   @FormParam("damping") Double damping,
                                   @FormParam("width") Double width,
                                   @FormParam("time") Double time,
                                   @FormParam("feedback") Double feedback,
                                   @FormParam("mix") Double mix,
                                   @FormParam("bits") Double bits,
                                   @FormParam("frequency") Double frequency,
                                   @FormParam("waveform") Double waveform,
                                   @FormParam("delay") Double delay,
                                   @FormParam("voices") Double voices,
                                   @FormParam("spread") Double spread,
                                   // Twin compressor params
                                   @FormParam("softThreshold") Double softThreshold,
                                   @FormParam("softRatio") Double softRatio,
                                   @FormParam("softAttack") Double softAttack,
                                   @FormParam("softRelease") Double softRelease,
                                   @FormParam("softMakeup") Double softMakeup,
                                   @FormParam("hardThreshold") Double hardThreshold,
                                   @FormParam("hardRatio") Double hardRatio,
                                   @FormParam("hardAttack") Double hardAttack,
                                   @FormParam("hardRelease") Double hardRelease,
                                   @FormParam("hardMakeup") Double hardMakeup,
                                   @FormParam("wiring") Double wiring,
                                   @FormParam("phase") Double phase,
                                   // EQ band params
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
                                   @FormParam("q-12000") Double q12000,
                                   // Pitch shifter params
                                   @FormParam("semitones") Double semitones,
                                   @FormParam("cents") Double cents,
                                   @FormParam("windowMs") Double windowMs,
                                   @FormParam("overlap") Double overlap) {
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
        if (reduction != null) pipeline.setEffectParam(effectId, "reduction", reduction);
        if (hold != null) pipeline.setEffectParam(effectId, "hold", hold);
        if (rate != null) pipeline.setEffectParam(effectId, "rate", rate);
        if (depth != null) pipeline.setEffectParam(effectId, "depth", depth);
        if (stages != null) pipeline.setEffectParam(effectId, "stages", stages);
        if (size != null) pipeline.setEffectParam(effectId, "size", size);
        if (decay != null) pipeline.setEffectParam(effectId, "decay", decay);
        if (damping != null) pipeline.setEffectParam(effectId, "damping", damping);
        if (width != null) pipeline.setEffectParam(effectId, "width", width);
        if (time != null) pipeline.setEffectParam(effectId, "time", time);
        if (feedback != null) pipeline.setEffectParam(effectId, "feedback", feedback);
        if (mix != null) pipeline.setEffectParam(effectId, "mix", mix);
        if (bits != null) pipeline.setEffectParam(effectId, "bits", bits);
        if (frequency != null) pipeline.setEffectParam(effectId, "frequency", frequency);
        if (waveform != null) pipeline.setEffectParam(effectId, "waveform", waveform);
        if (delay != null) pipeline.setEffectParam(effectId, "delay", delay);
        if (voices != null) pipeline.setEffectParam(effectId, "voices", voices);
        if (spread != null) pipeline.setEffectParam(effectId, "spread", spread);
        if (softThreshold != null) pipeline.setEffectParam(effectId, "softThreshold", softThreshold);
        if (softRatio != null) pipeline.setEffectParam(effectId, "softRatio", softRatio);
        if (softAttack != null) pipeline.setEffectParam(effectId, "softAttack", softAttack);
        if (softRelease != null) pipeline.setEffectParam(effectId, "softRelease", softRelease);
        if (softMakeup != null) pipeline.setEffectParam(effectId, "softMakeup", softMakeup);
        if (hardThreshold != null) pipeline.setEffectParam(effectId, "hardThreshold", hardThreshold);
        if (hardRatio != null) pipeline.setEffectParam(effectId, "hardRatio", hardRatio);
        if (hardAttack != null) pipeline.setEffectParam(effectId, "hardAttack", hardAttack);
        if (hardRelease != null) pipeline.setEffectParam(effectId, "hardRelease", hardRelease);
        if (hardMakeup != null) pipeline.setEffectParam(effectId, "hardMakeup", hardMakeup);
        if (wiring != null) pipeline.setEffectParam(effectId, "wiring", wiring);
        if (phase != null) pipeline.setEffectParam(effectId, "phase", phase);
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
        if (semitones != null) pipeline.setEffectParam(effectId, "semitones", semitones);
        if (cents != null) pipeline.setEffectParam(effectId, "cents", cents);
        if (windowMs != null) pipeline.setEffectParam(effectId, "windowMs", windowMs);
        if (overlap != null) pipeline.setEffectParam(effectId, "overlap", overlap);
        return Response.ok(Map.of("status", "ok")).build();
    }

    @POST
    @Path("/effects/{id}/bypass")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response setEffectBypass(@PathParam("id") int effectId,
                                    @FormParam("bypass") boolean bypass) {
        pipeline.setEffectBypass(effectId, bypass);
        return Response.ok(Map.of("status", "ok")).build();
    }

    @POST
    @Path("/effects/{id}/trim")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response setEffectTrim(@PathParam("id") int effectId,
                                  @FormParam("lowCutFreq") Double lowCutFreq,
                                  @FormParam("highCutFreq") Double highCutFreq,
                                  @FormParam("trimBypass") Boolean trimBypass) {
        if (lowCutFreq != null) pipeline.setEffectTrimParam(effectId, "lowCutFreq", lowCutFreq);
        if (highCutFreq != null) pipeline.setEffectTrimParam(effectId, "highCutFreq", highCutFreq);
        if (trimBypass != null) pipeline.setEffectTrimBypass(effectId, trimBypass);
        return Response.ok(Map.of("status", "ok")).build();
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
        status.put("inputLufs", pipeline.getInputLufs());
        status.put("inputClipping", pipeline.isInputClipping());
        status.put("outputPeakDb", pipeline.getOutputPeakDb());
        status.put("outputRmsDb", pipeline.getOutputRmsDb());
        status.put("outputLufs", pipeline.getOutputLufs());
        status.put("outputClipping", pipeline.isOutputClipping());
        status.put("effects", pipeline.getEffectStates());
        return Response.ok(status).build();
    }
}
