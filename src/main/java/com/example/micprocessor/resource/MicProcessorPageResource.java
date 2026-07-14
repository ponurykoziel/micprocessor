package com.example.micprocessor.resource;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import org.thymeleaf.TemplateEngine;

@Path("")
public class MicProcessorPageResource {

    @Inject
    TemplateEngine templateEngine;

    @jakarta.ws.rs.core.Context
    SecurityContext securityContext;

    @GET
    @Path("/login.html")
    @Produces(MediaType.TEXT_HTML)
    public Response loginPage(@QueryParam("error") String error) {
        org.thymeleaf.context.Context ctx = new org.thymeleaf.context.Context();
        if (error != null && !error.isBlank()) {
            ctx.setVariable("error", error);
        }
        return Response.ok(templateEngine.process("login", ctx)).build();
    }

    @GET
    @Path("/login-failed.html")
    @Produces(MediaType.TEXT_HTML)
    public Response loginFailedPage(@QueryParam("reason") String reason) {
        org.thymeleaf.context.Context ctx = new org.thymeleaf.context.Context();
        String message = "Your session expired or credentials are invalid.";
        if ("deleted".equals(reason)) {
            message = "Your account has been deleted.";
        } else if ("expired".equals(reason)) {
            message = "Your session has expired.";
        }
        ctx.setVariable("message", message);
        return Response.ok(templateEngine.process("login-failed", ctx)).build();
    }

    @GET
    @Path("/")
    @Produces(MediaType.TEXT_HTML)
    public Response dashboard() {
        org.thymeleaf.context.Context ctx = new org.thymeleaf.context.Context();
        ctx.setVariable("isAdmin", isAdmin());
        return Response.ok(templateEngine.process("dashboard", ctx)).build();
    }

    @GET
    @Path("/ui/clips")
    @Produces(MediaType.TEXT_HTML)
    public Response clips() {
        org.thymeleaf.context.Context ctx = new org.thymeleaf.context.Context();
        ctx.setVariable("isAdmin", isAdmin());
        return Response.ok(templateEngine.process("clips", ctx)).build();
    }

    @GET
    @Path("/ui/clips/new")
    @Produces(MediaType.TEXT_HTML)
    public Response createClip() {
        org.thymeleaf.context.Context ctx = new org.thymeleaf.context.Context();
        ctx.setVariable("isAdmin", isAdmin());
        return Response.ok(templateEngine.process("createClip", ctx)).build();
    }

    @GET
    @Path("/ui/live")
    @Produces(MediaType.TEXT_HTML)
    public Response live() {
        org.thymeleaf.context.Context ctx = new org.thymeleaf.context.Context();
        ctx.setVariable("isAdmin", isAdmin());
        return Response.ok(templateEngine.process("live", ctx)).build();
    }

    @GET
    @Path("/ui/server-live")
    @Produces(MediaType.TEXT_HTML)
    public Response serverLive() {
        org.thymeleaf.context.Context ctx = new org.thymeleaf.context.Context();
        ctx.setVariable("isAdmin", isAdmin());
        return Response.ok(templateEngine.process("serverLive", ctx)).build();
    }

    @GET
    @Path("/ui/clips/{id}")
    @Produces(MediaType.TEXT_HTML)
    public Response clipDetail(@jakarta.ws.rs.PathParam("id") String id) {
        org.thymeleaf.context.Context ctx = new org.thymeleaf.context.Context();
        ctx.setVariable("clipId", id);
        ctx.setVariable("isAdmin", isAdmin());
        return Response.ok(templateEngine.process("clipDetail", ctx)).build();
    }

    @POST
    @Path("/logout")
    @Produces(MediaType.TEXT_HTML)
    public Response logout() {
        return Response.status(Response.Status.FOUND)
                .header("Location", "/login.html?error=Logged+out")
                .header("Set-Cookie", "micprocessor_session=; Max-Age=0; Path=/; HttpOnly; SameSite=Lax")
                .build();
    }

    private boolean isAdmin() {
        return securityContext != null && securityContext.isUserInRole("admin");
    }
}
