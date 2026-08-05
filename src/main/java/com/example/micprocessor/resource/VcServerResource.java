package com.example.micprocessor.resource;

import com.example.micprocessor.vc.server.VcClientSession;
import com.example.micprocessor.vc.server.VcRoom;
import com.example.micprocessor.vc.server.VcServer;
import com.example.micprocessor.vc.server.VcServerConfig;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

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
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("clientId", session.getClientId());
            m.put("nickname", session.getNickname());
            VcRoom room = session.getCurrentRoom();
            m.put("room", room != null ? room.getName() + " (" + room.getId() + ")" : "—");
            m.put("muted", session.isMuted());
            m.put("connected", session.isConnected());
            long ageMs = System.currentTimeMillis() - session.getLastHeartbeat();
            m.put("lastHeartbeatSec", ageMs / 1000.0);
            m.put("playoutReady", session.isPlayoutReady());
            m.put("playoutBuffered", session.getPlayoutBuffer().available());
            list.add(m);
        }
        return Response.ok(list).build();
    }

    @GET
    @Path("/rooms")
    public Response rooms() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (VcRoom room : vcServer.getRooms().values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", room.getId());
            m.put("name", room.getName());
            m.put("participantCount", room.getParticipantCount());
            m.put("participants", List.of(room.getParticipantNames()));
            list.add(m);
        }
        return Response.ok(list).build();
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
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", room.getId());
            m.put("name", room.getName());
            m.put("participantCount", room.getParticipantCount());
            m.put("participants", List.of(room.getParticipantNames()));
            m.put("peakDb", room.getPeakDb());
            m.put("peakHistory", room.getPeakHistory());
            list.add(m);
        }
        return Response.ok(list).build();
    }
}
