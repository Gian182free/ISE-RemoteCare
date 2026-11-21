package model;

import org.junit.jupiter.api.Test;
import remotecare.model.config.LoadConfig;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the LoadConfig class, ensuring correct loading of configuration from JSON files.
 */
class LoadConfigTest {

    // Test to ensure that the LoadConfig class correctly loads the configuration from the JSON file.
    @Test
    void testLoadConfigurationSuccessfully() {
        LoadConfig config = LoadConfig.load();
        
        assertNotNull(config, "Config should not be null");
        assertEquals(50, config.getMapSize(), "Map size should match JSON configuration");
        
        assertFalse(config.getInitialFleet().isEmpty(), "Ambulance fleet should be loaded");
        assertFalse(config.getHospitals().isEmpty(), "Hospitals should be loaded");
        assertFalse(config.getNurses().isEmpty(), "Nurses should be loaded");
        assertFalse(config.getDoctors().isEmpty(), "Doctors should be loaded");
        assertFalse(config.getPatients().isEmpty(), "Patients should be loaded");
    }

    // Test to ensure that the LoadConfig class correctly handles an empty configuration file.
    @Test
    void testFallbackDefaultConfig() {
        LoadConfig defaultConfig = LoadConfig.loadDefault();
        
        assertNotNull(defaultConfig, "Default config should not be null");
        assertEquals(50, defaultConfig.getMapSize());
        assertTrue(defaultConfig.getInitialFleet().isEmpty(), "Default fleet should be empty");
    }
}
