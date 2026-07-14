package com.example.micprocessor.resource;

import com.example.micprocessor.domain.SoundClip;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.util.List;

@Path("/api/clips")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class SoundClipResource {

    @GET
    @RolesAllowed({"user", "admin"})
    public List<SoundClip> listAll() {
        return SoundClip.listAll();
    }

    @GET
    @Path("/{id}")
    @RolesAllowed({"user", "admin"})
    public SoundClip getById(@PathParam("id") String id) {
        SoundClip clip = SoundClip.findById(id);
        if (clip == null) {
            throw new NotFoundException("Sound clip not found: " + id);
        }
        return clip;
    }

    @POST
    @RolesAllowed({"admin"})
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response create(@FormParam("title") String title,
                           @FormParam("fileName") String fileName,
                           @FormParam("durationSeconds") Double durationSeconds) {
        SoundClip clip = SoundClip.create(title, fileName, durationSeconds);
        clip.persist();
        return Response.seeOther(URI.create("/ui/clips")).build();
    }

    @POST
    @Path("/{id}/delete")
    @RolesAllowed({"admin"})
    public Response delete(@PathParam("id") String id) {
        SoundClip clip = SoundClip.findById(id);
        if (clip == null) {
            throw new NotFoundException("Sound clip not found: " + id);
        }
        clip.delete();
        return Response.seeOther(URI.create("/ui/clips")).build();
    }
}
