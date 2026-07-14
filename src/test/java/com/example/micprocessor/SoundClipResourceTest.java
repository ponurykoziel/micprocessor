package com.example.micprocessor;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsString;

@QuarkusTest
public class SoundClipResourceTest {

    @Test
    public void testIndexPageRequiresAuth() {
        given()
            .redirects().follow(false)
            .when().get("/")
            .then()
            .statusCode(302);
    }

    @Test
    public void testIndexPageWithAuth() {
        given()
            .auth().preemptive().basic("admin", "admin")
            .when().get("/")
            .then()
            .statusCode(200)
            .body(containsString("MicProcessor"));
    }

    @Test
    public void testApiClipsRequiresAuth() {
        given()
            .redirects().follow(false)
            .when().get("/api/clips")
            .then()
            .statusCode(302);
    }

    @Test
    public void testApiClipsWithAuth() {
        given()
            .auth().preemptive().basic("admin", "admin")
            .when().get("/api/clips")
            .then()
            .statusCode(200);
    }
}
