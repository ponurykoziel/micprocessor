package com.example.micprocessor.resource;

import com.example.micprocessor.service.LogService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.*;

@Path("/api/log")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"user", "admin"})
public class LogResource {

    @Inject
    LogService logService;

    @GET
    public Response getAll(@QueryParam("since") @DefaultValue("0") int since) {
        List<LogService.Entry> entries;
        if (since > 0) {
            entries = logService.getSince(since);
        } else {
            entries = logService.getAll();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (LogService.Entry e : entries) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("time", e.time().toString());
            m.put("message", e.message());
            m.put("color", e.color());
            result.add(m);
        }
        return Response.ok(Map.of("entries", result, "total", logService.size())).build();
    }

    @POST
    @Path("/clear")
    public Response clear() {
        logService.clear();
        return Response.ok(Map.of("status", "cleared")).build();
    }

    @POST
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response append(@FormParam("message") String message,
                            @FormParam("color") String color) {
        if (message == null || message.isBlank()) {
            return Response.status(400).entity(Map.of("error", "message required")).build();
        }
        logService.log(message, color);
        return Response.ok(Map.of("status", "ok")).build();
    }
}
