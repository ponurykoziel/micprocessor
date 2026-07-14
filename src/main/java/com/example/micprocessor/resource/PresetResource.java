package com.example.micprocessor.resource;

import com.example.micprocessor.audio.AudioPipeline;
import com.example.micprocessor.domain.Preset;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Path("/api/presets")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"user", "admin"})
public class PresetResource {

    private static final Logger LOG = Logger.getLogger(PresetResource.class);

    @Inject
    AudioPipeline pipeline;

    @GET
    public List<Preset> listAll() {
        return Preset.listAll();
    }

    @POST
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    @Transactional
    public Response save(@FormParam("name") String name) {
        if (name == null || name.isBlank()) {
            return Response.status(422).entity(Map.of("error", "name is required")).build();
        }
        Preset p = Preset.create(
                name.trim(),
                pipeline.getVolume(),
                pipeline.getEffectMix(),
                pipeline.getDelayTimeMs(),
                pipeline.getFeedback(),
                pipeline.isMuted(),
                pipeline.isEffectOn(),
                pipeline.isBypass()
        );
        p.persist();
        LOG.infof("Preset saved: %s (%s)", p.name, p.id);
        return Response.seeOther(URI.create("/ui/server-live")).build();
    }

    @POST
    @Path("/{id}/apply")
    @Transactional
    public Response apply(@PathParam("id") String id) {
        Preset p = Preset.findById(id);
        if (p == null) {
            return Response.status(404).entity(Map.of("error", "Preset not found: " + id)).build();
        }
        pipeline.setVolume(p.volume);
        pipeline.setEffectMix(p.effectMix);
        pipeline.setDelayTimeMs(p.delayTimeMs);
        pipeline.setFeedback(p.feedback);
        pipeline.setMuted(p.muted);
        pipeline.setEffectOn(p.effectOn);
        pipeline.setBypass(p.bypass);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", p.id);
        result.put("name", p.name);
        result.put("volume", p.volume);
        result.put("effectMix", p.effectMix);
        result.put("delayTimeMs", p.delayTimeMs);
        result.put("feedback", p.feedback);
        result.put("muted", p.muted);
        result.put("effectOn", p.effectOn);
        result.put("bypass", p.bypass);
        LOG.infof("Preset applied: %s (%s)", p.name, p.id);
        return Response.ok(result).build();
    }

    @POST
    @Path("/{id}/delete")
    @Transactional
    public Response delete(@PathParam("id") String id) {
        Preset p = Preset.findById(id);
        if (p == null) {
            return Response.status(404).entity(Map.of("error", "Preset not found: " + id)).build();
        }
        String name = p.name;
        p.delete();
        LOG.infof("Preset deleted: %s (%s)", name, id);
        return Response.seeOther(URI.create("/ui/server-live")).build();
    }
}
