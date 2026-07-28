package com.example.micprocessor.vc.server;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link VcServerSetup} (POJO tests).
 */
class VcServerSetupTest {

    @Test
    @DisplayName("Constructor sets all fields")
    void constructorSetsFields() {
        VcServerSetup setup = new VcServerSetup(32, 8, 1);
        assertEquals(32, setup.getMaxClients());
        assertEquals(8, setup.getMaxClientsPerRoom());
        assertEquals(1, setup.getProtocolVersion());
    }

    @Test
    @DisplayName("Default constructor creates zeroed object")
    void defaultConstructor() {
        VcServerSetup setup = new VcServerSetup();
        assertEquals(0, setup.getMaxClients());
        assertEquals(0, setup.getMaxClientsPerRoom());
        assertEquals(0, setup.getProtocolVersion());
    }

    @Test
    @DisplayName("Setters work correctly")
    void settersWork() {
        VcServerSetup setup = new VcServerSetup();
        setup.setMaxClients(64);
        setup.setMaxClientsPerRoom(16);
        setup.setProtocolVersion(2);

        assertEquals(64, setup.getMaxClients());
        assertEquals(16, setup.getMaxClientsPerRoom());
        assertEquals(2, setup.getProtocolVersion());
    }

    @Test
    @DisplayName("toString contains all fields")
    void toStringContainsFields() {
        VcServerSetup setup = new VcServerSetup(32, 8, 1);
        String str = setup.toString();
        assertTrue(str.contains("32"));
        assertTrue(str.contains("8"));
        assertTrue(str.contains("1"));
    }
}