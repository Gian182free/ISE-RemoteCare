package model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import remotecare.model.config.LoadConfig;

// Unit tests for the LoadConfig class, ensuring proper loading of configuration from JSON and fallback to default values.
class LoadConfigTest {

    @Test
    void testLoadConfigurationSuccessfully() {
        final LoadConfig config = LoadConfig.load();

        assertNotNull(config, "Config should not be null");
        assertEquals(50, config.getMapSize(), "Map size should match JSON configuration");

        assertFalse(config.getAmbulances().getAllAmbulances().isEmpty(), "Ambulance fleet should be loaded");
        assertFalse(config.getHospitals().all().isEmpty(), "Hospitals should be loaded");
        assertFalse(config.getNurses().all().isEmpty(), "Nurses should be loaded");
        assertFalse(config.getDoctors().all().isEmpty(), "Doctors should be loaded");
        assertFalse(config.getPatients().all().isEmpty(), "Patients should be loaded");
    }

    @Test
    void testFallbackDefaultConfig() {
        final LoadConfig defaultConfig = LoadConfig.loadDefault();

        assertNotNull(defaultConfig, "Default config should not be null");
        assertEquals(50, defaultConfig.getMapSize());
        assertTrue(defaultConfig.getAmbulances().getAllAmbulances().isEmpty(), "Default fleet should be empty");
        assertTrue(defaultConfig.getHospitals().all().isEmpty(), "Default hospitals should be empty");
        assertTrue(defaultConfig.getNurses().all().isEmpty(), "Default nurses should be empty");
        assertTrue(defaultConfig.getDoctors().all().isEmpty(), "Default doctors should be empty");
        assertTrue(defaultConfig.getPatients().all().isEmpty(), "Default patients should be empty");
    }
}