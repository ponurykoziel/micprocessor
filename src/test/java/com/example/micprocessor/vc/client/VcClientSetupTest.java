package com.example.micprocessor.vc.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link VcClientSetup} and {@link VcClientConfig} (POJO tests).
 */
class VcClientSetupTest {

    @Test
    @DisplayName("Constructor sets all fields")
    void constructorSetsFields() {
        VcClientSetup setup = new VcClientSetup("example.com", 1, "alice");
        assertEquals("example.com", setup.getServerHost());
        assertEquals(1, setup.getProtocolVersion());
        assertEquals("alice", setup.getNickname());
    }

    @Test
    @DisplayName("Default constructor creates empty object")
    void defaultConstructor() {
        VcClientSetup setup = new VcClientSetup();
        assertNull(setup.getServerHost());
        assertEquals(0, setup.getProtocolVersion());
        assertNull(setup.getNickname());
    }

    @Test
    @DisplayName("Setters work correctly")
    void settersWork() {
        VcClientSetup setup = new VcClientSetup();
        setup.setServerHost("remote.host");
        setup.setProtocolVersion(2);
        setup.setNickname("bob");

        assertEquals("remote.host", setup.getServerHost());
        assertEquals(2, setup.getProtocolVersion());
        assertEquals("bob", setup.getNickname());
    }

    @Test
    @DisplayName("toString contains all fields")
    void toStringContainsFields() {
        VcClientSetup setup = new VcClientSetup("host.example", 1, "tester");
        String str = setup.toString();
        assertTrue(str.contains("host.example"));
        assertTrue(str.contains("1"));
        assertTrue(str.contains("tester"));
    }
}