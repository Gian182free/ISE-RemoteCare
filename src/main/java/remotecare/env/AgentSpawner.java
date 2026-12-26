package remotecare.env;

import jason.runtime.RuntimeServices;
import remotecare.model.config.LoadConfig;

import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.HashSet;
import java.util.Set;

/** Spawns the simulation agents dynamically, based on the loaded configuration. */
final class AgentSpawner {

    private static final Logger LOGGER = Logger.getLogger(AgentSpawner.class.getName());
    private static final String ASL_BASE_PATH = "src/main/asl/";

    private final Set<String> spawnedAgents = new HashSet<>();

    synchronized void spawnFromConfig(final RuntimeServices rs, final LoadConfig config) {
        if (rs == null || config == null) {
            return;
        }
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
    }

    private void spawnSingle(final RuntimeServices rs, final String agentId, final String aslFileName) {
        if (agentId == null || agentId.isBlank() || !spawnedAgents.add(agentId)) {
            return;
        }
        final String aslPath = ASL_BASE_PATH + aslFileName;
        try {
            final String created = rs.createAgent(agentId, aslPath, null, null, null, null, null);
            final String targetName = (created != null && !created.isBlank()) ? created : agentId;
            rs.startAgent(targetName);
            LOGGER.info("Spawned agent: " + targetName + " using " + aslPath);
        } catch (final Exception e) {
            spawnedAgents.remove(agentId);
            LOGGER.log(Level.WARNING, "Failed to spawn " + agentId + " from " + aslPath, e);
        }
    }
}