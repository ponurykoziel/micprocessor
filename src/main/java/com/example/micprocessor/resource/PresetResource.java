package com.example.micprocessor.resource;

import com.example.micprocessor.audio.AudioPipeline;
import com.example.micprocessor.audio.EffectSnapshot;
import com.example.micprocessor.domain.Preset;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Path("/api/presets")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"user", "admin"})
public class PresetResource {

    private static final Logger LOG = Logger.getLogger(PresetResource.class);

    @Inject
    AudioPipeline pipeline;

    @Inject
    ObjectMapper objectMapper;

    @GET
    public List<Map<String, Object>> listAll() {
        List<Preset> presets = Preset.listAll();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Preset p : presets) {
            result.add(enrich(p));
        }
        return result;
    }

    @GET
    @Path("/{id}")
    public Response getOne(@PathParam("id") String id) {
        Preset p = Preset.findById(id);
        if (p == null) {
            return Response.status(404).entity(Map.of("error", "Preset not found: " + id)).build();
        }
        return Response.ok(enrich(p)).build();
    }

    @POST
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    @Transactional
    public Response save(@FormParam("name") String name) {
        if (name == null || name.isBlank()) {
            return Response.status(422).entity(Map.of("error", "name is required")).build();
        }
        try {
            List<EffectSnapshot> snapshots = pipeline.getChainSnapshot();
            String chainJson = objectMapper.writeValueAsString(snapshots);
            Preset p = Preset.create(name.trim(), pipeline.getVolume(), pipeline.isMuted(), chainJson);
            p.persist();
            LOG.infof("Preset saved: %s (%s) — %d effects", p.name, p.id, snapshots.size());
            return Response.ok(enrich(p)).build();
        } catch (Exception e) {
            LOG.error("Failed to save preset", e);
            return Response.status(500).entity(Map.of("error", "Failed to save preset: " + e.getMessage())).build();
        }
    }

    @POST
    @Path("/{id}/apply")
    @Transactional
    public Response apply(@PathParam("id") String id) {
        Preset p = Preset.findById(id);
        if (p == null) {
            return Response.status(404).entity(Map.of("error", "Preset not found: " + id)).build();
        }
        try {
            if (p.chainJson != null && !p.chainJson.isBlank()) {
                List<EffectSnapshot> snapshots = objectMapper.readValue(
                    p.chainJson, new TypeReference<List<EffectSnapshot>>() {});
                pipeline.loadChainSnapshot(snapshots);
            }
            pipeline.setVolume(p.volume);
            pipeline.setMuted(p.muted);
        } catch (Exception e) {
            LOG.error("Failed to apply preset", e);
            return Response.status(500).entity(Map.of("error", "Failed to apply preset: " + e.getMessage())).build();
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", p.id);
        result.put("name", p.name);
        result.put("volume", p.volume);
        result.put("muted", p.muted);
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
        return Response.ok(Map.of("status", "deleted", "id", id)).build();
    }

    // ── Helpers ──────────────────────────────────────────────────────

    private Map<String, Object> enrich(Preset p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id);
        m.put("name", p.name);
        m.put("volume", p.volume);
        m.put("muted", p.muted);
        m.put("chainSummary", buildChainSummary(p.chainJson));
        return m;
    }

    private String buildChainSummary(String chainJson) {
        if (chainJson == null || chainJson.isBlank()) {
            return "—";
        }
        try {
            List<EffectSnapshot> snapshots = objectMapper.readValue(
                chainJson, new TypeReference<List<EffectSnapshot>>() {});
            if (snapshots.isEmpty()) return "empty chain";
            return snapshots.stream()
                .map(s -> capitalize(s.type()))
                .collect(Collectors.joining(" → "));
        } catch (Exception e) {
            return "—";
        }
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return s.substring(0, 1).toUpperCase() + s.substring(1);
    }
}
