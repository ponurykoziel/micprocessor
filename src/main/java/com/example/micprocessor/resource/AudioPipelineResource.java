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
        LOG.info("GET /api/audio/devices — enumerating");
        var inputs = pipeline.listInputDevices();
        var outputs = pipeline.listOutputDevices();
        LOG.infof("  inputs=%d, outputs=%d", inputs.size(), outputs.size());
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
    @Path("/effect-mix")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response setEffectMix(@FormParam("value") double value) {
        pipeline.setEffectMix(value / 100.0);
        return Response.ok(Map.of("effectMix", pipeline.getEffectMix())).build();
    }

    @POST
    @Path("/delay-time")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response setDelayTime(@FormParam("value") double value) {
        pipeline.setDelayTimeMs(value);
        return Response.ok(Map.of("delayTimeMs", pipeline.getDelayTimeMs())).build();
    }

    @POST
    @Path("/feedback")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response setFeedback(@FormParam("value") double value) {
        pipeline.setFeedback(value / 100.0);
        return Response.ok(Map.of("feedback", pipeline.getFeedback())).build();
    }

    @POST
    @Path("/mute")
    public Response toggleMute(@FormParam("muted") boolean muted) {
        pipeline.setMuted(muted);
        return Response.ok(Map.of("muted", pipeline.isMuted())).build();
    }

    @POST
    @Path("/effect-toggle")
    public Response toggleEffect(@FormParam("on") boolean on) {
        pipeline.setEffectOn(on);
        return Response.ok(Map.of("effectOn", pipeline.isEffectOn())).build();
    }

    @POST
    @Path("/bypass")
    public Response toggleBypass(@FormParam("bypass") boolean bypass) {
        pipeline.setBypass(bypass);
        return Response.ok(Map.of("bypass", pipeline.isBypass())).build();
    }

    @GET
    @Path("/status")
    public Response status() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("running", pipeline.isRunning());
        status.put("volume", pipeline.getVolume());
        status.put("effectMix", pipeline.getEffectMix());
        status.put("delayTimeMs", pipeline.getDelayTimeMs());
        status.put("feedback", pipeline.getFeedback());
        status.put("muted", pipeline.isMuted());
        status.put("effectOn", pipeline.isEffectOn());
        status.put("bypass", pipeline.isBypass());
        status.put("inputName", pipeline.getCurrentInputName() != null ? pipeline.getCurrentInputName() : "default");
        status.put("outputName", pipeline.getCurrentOutputName() != null ? pipeline.getCurrentOutputName() : "default");
        status.put("format", pipeline.getFormatDescription() != null ? pipeline.getFormatDescription() : "—");
        status.put("inputPeakDb", pipeline.getInputPeakDb());
        status.put("inputRmsDb", pipeline.getInputRmsDb());
        status.put("outputPeakDb", pipeline.getOutputPeakDb());
        status.put("outputRmsDb", pipeline.getOutputRmsDb());
        return Response.ok(status).build();
    }
}
