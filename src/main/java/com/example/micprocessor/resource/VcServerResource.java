package com.example.micprocessor.resource;

import com.example.micprocessor.audio.EffectChain;
import com.example.micprocessor.audio.TrimFilter;
import com.example.micprocessor.vc.server.VcClientSession;
import com.example.micprocessor.vc.server.VcRoom;
import com.example.micprocessor.vc.server.VcServer;
import com.example.micprocessor.vc.server.VcServerConfig;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.Instant;
import java.util.*;

@Path("/api/vc")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"user", "admin"})
public class VcServerResource {

    @Inject
    VcServer vcServer;

    @Inject
    VcServerConfig vcServerConfig;

    @GET
    @Path("/status")
    public Response status() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("enabled", vcServer.isEnabled());
        s.put("running", vcServer.isRunning());
        s.put("sessionCount", vcServer.getSessionCount());
        s.put("roomCount", vcServer.getRoomCount());
        s.put("config", Map.of(
            "maxClients", vcServerConfig.getMaxClients(),
            "maxClientsPerRoom", vcServerConfig.getMaxClientsPerRoom(),
            "protocolVersion", vcServerConfig.getProtocolVersion(),
            "tickIntervalMs", vcServerConfig.getTickIntervalMs(),
            "frameSamples", vcServerConfig.getFrameSamples(),
            "playoutCapacity", vcServerConfig.getPlayoutCapacity(),
            "playoutPredelayFrames", vcServerConfig.getPlayoutPredelayFrames()
        ));
        return Response.ok(s).build();
    }

    @GET
    @Path("/sessions")
    public Response sessions() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (VcClientSession session : vcServer.getSessions().values()) {
            list.add(sessionToMap(session));
        }
        return Response.ok(list).build();
    }

    @POST
    @Path("/sessions/{id}/kick")
    public Response kickSession(@PathParam("id") String clientId) {
        if (!vcServer.kickSession(clientId)) {
            return Response.status(404).entity(Map.of("error", "Session not found: " + clientId)).build();
        }
        return Response.ok(Map.of("status", "kicked")).build();
    }

    @POST
    @Path("/sessions/{id}/mute")
    public Response muteSession(@PathParam("id") String clientId) {
        VcClientSession session = vcServer.getSession(clientId);
        if (session == null) {
            return Response.status(404).entity(Map.of("error", "Session not found: " + clientId)).build();
        }
        session.setMuted(true);
        return Response.ok(Map.of("status", "muted")).build();
    }

    @POST
    @Path("/sessions/{id}/unmute")
    public Response unmuteSession(@PathParam("id") String clientId) {
        VcClientSession session = vcServer.getSession(clientId);
        if (session == null) {
            return Response.status(404).entity(Map.of("error", "Session not found: " + clientId)).build();
        }
        session.setMuted(false);
        return Response.ok(Map.of("status", "unmuted")).build();
    }

    @POST
    @Path("/sessions/{id}/move")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response moveSession(@PathParam("id") String clientId,
                                @FormParam("roomId") String roomId) {
        VcClientSession session = vcServer.getSession(clientId);
        if (session == null) {
            return Response.status(404).entity(Map.of("error", "Session not found: " + clientId)).build();
        }
        VcRoom targetRoom = vcServer.getRooms().get(roomId);
        if (targetRoom == null) {
            return Response.status(404).entity(Map.of("error", "Room not found: " + roomId)).build();
        }
        session.joinRoom(targetRoom);
        return Response.ok(Map.of("status", "moved", "roomId", roomId, "roomName", targetRoom.getName())).build();
    }

    @GET
    @Path("/rooms")
    public Response rooms() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (VcRoom room : vcServer.getRooms().values()) {
            list.add(roomToMap(room));
        }
        return Response.ok(list).build();
    }

    @POST
    @Path("/rooms")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response createRoom(@FormParam("name") String name) {
        if (name == null || name.isBlank()) {
            return Response.status(400).entity(Map.of("error", "Room name is required")).build();
        }
        VcRoom room = vcServer.createRoom(name);
        return Response.ok(roomToMap(room)).build();
    }

    @DELETE
    @Path("/rooms/{id}")
    public Response deleteRoom(@PathParam("id") String roomId) {
        try {
            if (!vcServer.deleteRoom(roomId)) {
                return Response.status(404).entity(Map.of("error", "Room not found: " + roomId)).build();
            }
            return Response.ok(Map.of("status", "deleted")).build();
        } catch (IllegalStateException e) {
            return Response.status(409).entity(Map.of("error", e.getMessage())).build();
        }
    }

    @GET
    @Path("/rooms/{id}")
    public Response roomDetail(@PathParam("id") String roomId) {
        VcRoom room = vcServer.getRooms().get(roomId);
        if (room == null) {
            return Response.status(404).entity(Map.of("error", "Room not found: " + roomId)).build();
        }
        Map<String, Object> m = roomToMap(room);
        m.put("peakDb", room.getPeakDb());
        m.put("peakHistory", room.getPeakHistory());

        // Per-participant detail
        List<Map<String, Object>> participants = new ArrayList<>();
        for (VcClientSession p : room.getParticipants()) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("clientId", p.getClientId());
            pm.put("nickname", p.getNickname());
            pm.put("muted", p.isMuted());
            pm.put("playoutBuffered", p.getPlayoutBuffer().available());
            participants.add(pm);
        }
        m.put("participants", participants);

        return Response.ok(m).build();
    }

    @GET
    @Path("/events")
    public Response events() {
        return Response.ok(vcServer.getEvents()).build();
    }

    @POST
    @Path("/start")
    public Response start() {
        if (!vcServer.isEnabled()) {
            return Response.status(400).entity(Map.of("error", "VC server is disabled")).build();
        }
        vcServer.start();
        return Response.ok(Map.of("status", "started", "running", vcServer.isRunning())).build();
    }

    @POST
    @Path("/stop")
    public Response stop() {
        vcServer.stop();
        return Response.ok(Map.of("status", "stopped", "running", vcServer.isRunning())).build();
    }

    @GET
    @Path("/rooms/volumes")
    public Response roomVolumes() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (VcRoom room : vcServer.getRooms().values()) {
            Map<String, Object> m = roomToMap(room);
            m.put("peakDb", room.getPeakDb());
            m.put("peakHistory", room.getPeakHistory());
            list.add(m);
        }
        return Response.ok(list).build();
    }

    // ── Room effect chain ───────────────────────────────────────────

    @GET
    @Path("/rooms/{roomId}/chain")
    public Response getRoomChain(@PathParam("roomId") String roomId) {
        VcRoom room = vcServer.getRooms().get(roomId);
        if (room == null) {
            return Response.status(404).entity(Map.of("error", "Room not found: " + roomId)).build();
        }
        EffectChain chain = room.getRoomChain();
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

    @POST
    @Path("/rooms/{roomId}/chain/add")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response addRoomEffect(@PathParam("roomId") String roomId,
                                  @FormParam("type") String type) {
        VcRoom room = vcServer.getRooms().get(roomId);
        if (room == null) {
            return Response.status(404).entity(Map.of("error", "Room not found: " + roomId)).build();
        }
        // Exclude vc and chain effect types — nonsensical in room context
        if ("vc".equals(type) || "chain".equals(type)) {
            return Response.status(400).entity(Map.of("error", "Effect type '" + type + "' is not allowed in room chains")).build();
        }
        try {
            EffectChain chain = room.getRoomChain();
            var entry = chain.add(type, EffectChain.createEffect(type));
            return Response.ok(Map.of("id", entry.id(), "type", entry.type())).build();
        } catch (IllegalArgumentException e) {
            return Response.status(400).entity(Map.of("error", e.getMessage())).build();
        }
    }

    @DELETE
    @Path("/rooms/{roomId}/chain/{effectId}")
    public Response removeRoomEffect(@PathParam("roomId") String roomId,
                                     @PathParam("effectId") int effectId) {
        VcRoom room = vcServer.getRooms().get(roomId);
        if (room == null) {
            return Response.status(404).entity(Map.of("error", "Room not found: " + roomId)).build();
        }
        boolean removed = room.getRoomChain().remove(effectId);
        return Response.ok(Map.of("removed", removed)).build();
    }

    @POST
    @Path("/rooms/{roomId}/chain/reorder")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response reorderRoomChain(@PathParam("roomId") String roomId,
                                     List<Integer> ids) {
        VcRoom room = vcServer.getRooms().get(roomId);
        if (room == null) {
            return Response.status(404).entity(Map.of("error", "Room not found: " + roomId)).build();
        }
        room.getRoomChain().reorder(ids);
        return Response.ok(Map.of("status", "ok")).build();
    }

    @POST
    @Path("/rooms/{roomId}/chain/effects/{effectId}")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response setRoomEffectParam(@PathParam("roomId") String roomId,
                                       @PathParam("effectId") int effectId,
                                       @FormParam("key") String key,
                                       @FormParam("value") Double value) {
        VcRoom room = vcServer.getRooms().get(roomId);
        if (room == null) {
            return Response.status(404).entity(Map.of("error", "Room not found: " + roomId)).build();
        }
        EffectChain.Entry entry = room.getRoomChain().getEntry(effectId);
        if (entry == null) {
            return Response.status(404).entity(Map.of("error", "Effect not found: " + effectId)).build();
        }
        if (key != null && value != null) {
            entry.effect().setParam(key, value);
        }
        return Response.ok(Map.of("status", "ok")).build();
    }

    @POST
    @Path("/rooms/{roomId}/chain/effects/{effectId}/bypass")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response setRoomEffectBypass(@PathParam("roomId") String roomId,
                                        @PathParam("effectId") int effectId,
                                        @FormParam("bypass") boolean bypass) {
        VcRoom room = vcServer.getRooms().get(roomId);
        if (room == null) {
            return Response.status(404).entity(Map.of("error", "Room not found: " + roomId)).build();
        }
        EffectChain.Entry entry = room.getRoomChain().getEntry(effectId);
        if (entry == null) {
            return Response.status(404).entity(Map.of("error", "Effect not found: " + effectId)).build();
        }
        entry.effect().setBypass(bypass);
        return Response.ok(Map.of("status", "ok")).build();
    }

    // ── Room-to-room routing ───────────────────────────────────────

    @GET
    @Path("/rooms/{roomId}/routes")
    public Response getRoomRoutes(@PathParam("roomId") String roomId) {
        VcRoom room = vcServer.getRooms().get(roomId);
        if (room == null) {
            return Response.status(404).entity(Map.of("error", "Room not found: " + roomId)).build();
        }
        Map<String, Float> routes = vcServer.getRoutesTo(roomId);
        List<Map<String, Object>> list = new ArrayList<>();
        for (var entry : routes.entrySet()) {
            VcRoom sourceRoom = vcServer.getRooms().get(entry.getKey());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("sourceId", entry.getKey());
            m.put("sourceName", sourceRoom != null ? sourceRoom.getName() : entry.getKey());
            m.put("targetId", roomId);
            m.put("targetName", room.getName());
            m.put("level", entry.getValue());
            list.add(m);
        }
        return Response.ok(list).build();
    }

    @GET
    @Path("/routes")
    public Response getAllRoutes() {
        Map<String, Float> allRoutes = vcServer.getAllRoutes();
        List<Map<String, Object>> list = new ArrayList<>();
        for (var entry : allRoutes.entrySet()) {
            String[] parts = entry.getKey().split("→", 2);
            if (parts.length != 2) continue;
            VcRoom sourceRoom = vcServer.getRooms().get(parts[0]);
            VcRoom targetRoom = vcServer.getRooms().get(parts[1]);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("sourceId", parts[0]);
            m.put("sourceName", sourceRoom != null ? sourceRoom.getName() : parts[0]);
            m.put("targetId", parts[1]);
            m.put("targetName", targetRoom != null ? targetRoom.getName() : parts[1]);
            m.put("level", entry.getValue());
            list.add(m);
        }
        return Response.ok(list).build();
    }

    @POST
    @Path("/rooms/{roomId}/routes")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response addRoute(@PathParam("roomId") String targetId,
                             @FormParam("sourceId") String sourceId,
                             @FormParam("level") Double level) {
        if (sourceId == null || sourceId.isBlank()) {
            return Response.status(400).entity(Map.of("error", "sourceId is required")).build();
        }
        float lvl = level != null ? (float) (double) level : 1.0f;
        try {
            vcServer.addRoute(sourceId, targetId, lvl);
            return Response.ok(Map.of("status", "added")).build();
        } catch (IllegalArgumentException e) {
            return Response.status(409).entity(Map.of("error", e.getMessage())).build();
        }
    }

    @DELETE
    @Path("/rooms/{roomId}/routes/{sourceId}")
    public Response removeRoute(@PathParam("roomId") String targetId,
                                @PathParam("sourceId") String sourceId) {
        boolean removed = vcServer.removeRoute(sourceId, targetId);
        if (!removed) {
            return Response.status(404).entity(Map.of("error", "Route not found: " + sourceId + " → " + targetId)).build();
        }
        return Response.ok(Map.of("status", "removed")).build();
    }

    // ── Helpers ────────────────────────────────────────────────────

    private static Map<String, Object> sessionToMap(VcClientSession session) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("clientId", session.getClientId());
        m.put("nickname", session.getNickname());
        VcRoom room = session.getCurrentRoom();
        m.put("roomId", room != null ? room.getId() : null);
        m.put("roomName", room != null ? room.getName() : null);
        m.put("muted", session.isMuted());
        m.put("connected", session.isConnected());
        m.put("connectedSince", Instant.ofEpochMilli(session.getConnectedSince()).toString());
        long ageMs = System.currentTimeMillis() - session.getLastHeartbeat();
        m.put("lastHeartbeatMs", ageMs);
        m.put("remoteAddress", session.getRemoteAddress());
        m.put("playoutReady", session.isPlayoutReady());
        m.put("playoutBuffered", session.getPlayoutBuffer().available());
        return m;
    }

    private static Map<String, Object> roomToMap(VcRoom room) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", room.getId());
        m.put("name", room.getName());
        m.put("participantCount", room.getParticipantCount());
        m.put("participants", List.of(room.getParticipantNames()));
        return m;
    }
}
