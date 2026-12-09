package remotecare.env;

import jason.runtime.RuntimeServices;
import remotecare.model.config.LoadConfig;

import java.util.logging.Level;
import java.util.logging.Logger;

// Helper class to spawn agents dynamically based on the simulation configuration.
final class AgentSpawner {

    private static final Logger LOGGER = Logger.getLogger(AgentSpawner.class.getName());
    private static final String ASL_BASE_PATH = "src/main/asl/";

    void spawnFromConfig(final RuntimeServices rs, final LoadConfig config) {
        if (rs == null || config == null) {
            return;
        }
        try {
            for (final var amb : config.getAmbulances().getAllAmbulances()) {
                spawnSingle(rs, amb.getId(), "ambulance.asl");
            }
            for (final var hosp : config.getHospitals().all()) {
                spawnSingle(rs, hosp.getId(), "hospital.asl");
            }
            for (final var nurse : config.getNurses().all()) {
                spawnSingle(rs, nurse.getId(), "nurse.asl");
            }
            for (final var doc : config.getDoctors().all()) {
                spawnSingle(rs, doc.getId(), "doctor.asl");
            }
            for (final var pat : config.getPatients().all()) {
                spawnSingle(rs, pat.name(), "patient.asl");
            }
        } catch (final Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to spawn agents dynamically from configuration", e);
        }
    }

    private void spawnSingle(final RuntimeServices rs, final String agentId, final String aslFileName)
            throws Exception {
        final String aslPath = ASL_BASE_PATH + aslFileName;
        rs.createAgent(agentId, aslPath, null, null, null, null, null);
        rs.startAgent(agentId);
        LOGGER.info("Spawned agent: " + agentId + " using " + aslPath);
    }
}