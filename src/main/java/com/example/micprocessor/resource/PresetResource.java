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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

            // Guard against chain effect loops before persisting
            try {
                validateNoChainLoops(snapshots);
            } catch (IllegalArgumentException e) {
                return Response.status(409).entity(Map.of("error", e.getMessage())).build();
            }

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

    // ── Chain effect loop detection ─────────────────────────────────

    /**
     * Validate that the given snapshots contain no chain-effect reference loops.
     * <p>
     * A loop exists if following chain-preset references from any snapshot
     * eventually leads back to a preset already visited on the current path.
     * </p>
     *
     * @throws IllegalArgumentException if a loop is detected
     */
    static void validateNoChainLoops(List<EffectSnapshot> snapshots) {
        // Collect all preset IDs referenced by chain effects in these snapshots
        Set<String> allReferenced = collectAllChainPresetIds(snapshots);
        // For each referenced preset, walk its chain to detect cycles
        for (String presetId : allReferenced) {
            walkChainTree(presetId, new HashSet<>());
        }
    }

    /**
     * Recursively walk the chain tree starting from a preset ID,
     * detecting if any chain effect references a preset already on the current path.
     */
    private static void walkChainTree(String presetId, Set<String> visited) {
        if (!visited.add(presetId)) {
            throw new IllegalArgumentException(
                "Loop detected: preset chain references cycle back to \"" + presetId + "\"");
        }
        Preset p = Preset.findById(presetId);
        if (p == null || p.chainJson == null || p.chainJson.isBlank()) return;
        try {
            // We need an ObjectMapper — use a local one since we're in a static context
            ObjectMapper mapper = new ObjectMapper();
            List<EffectSnapshot> inner = mapper.readValue(
                p.chainJson, new TypeReference<List<EffectSnapshot>>() {});
            for (String childId : collectAllChainPresetIds(inner)) {
                walkChainTree(childId, visited);
            }
        } catch (IllegalArgumentException e) {
            throw e; // re-throw loop detection
        } catch (Exception e) {
            // If we can't parse the chain JSON, skip — not a loop issue
        }
    }

    /**
     * Recursively collect all preset IDs referenced by chain effects in the given snapshots.
     */
    private static Set<String> collectAllChainPresetIds(List<EffectSnapshot> snapshots) {
        Set<String> ids = new HashSet<>();
        for (EffectSnapshot s : snapshots) {
            if ("chain".equals(s.type()) && s.chainPresetId() != null && !s.chainPresetId().isBlank()) {
                ids.add(s.chainPresetId());
            }
            // Recurse into inner chains
            if (!s.innerChain().isEmpty()) {
                ids.addAll(collectAllChainPresetIds(s.innerChain()));
            }
        }
        return ids;
    }
}
