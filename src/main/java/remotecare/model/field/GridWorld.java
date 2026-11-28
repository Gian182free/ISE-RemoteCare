package remotecare.model.field;

import java.util.List;
import java.util.Optional;

import remotecare.model.ambulance.AmbulanceDirectory;
import remotecare.model.ambulance.AmbulanceInfo;
import remotecare.model.config.LoadConfig;
import remotecare.model.general.Position;
import remotecare.model.patient.PatientDirectory;
import remotecare.model.patient.PatientInfo;

/**
 * Field model representing an obstacle-free grid holding the ambulance fleet
 * and tracking patient positions and ambulance boarding state.
 */
public final class GridWorld {

    private final int mapSize;
    private final AmbulanceDirectory ambulanceDirectory;
    private final PatientDirectory patientDirectory;

    /**
     * Initializes the grid world with the specified configuration.
     *
     * @param config the configuration containing map size and directories
     */
    public GridWorld(final LoadConfig config) {
        this.mapSize = config.getMapSize();
        this.ambulanceDirectory = config.getAmbulances();
        this.patientDirectory = config.getPatients();
    }

    public int getMapSize() {
        return mapSize;
    }

    public AmbulanceDirectory getAmbulanceDirectory() {
        return ambulanceDirectory;
    }

    public PatientDirectory getPatientDirectory() {
        return patientDirectory;
    }
    
    public synchronized void tick(final long currentTick) {
        for (final AmbulanceInfo ambulance : ambulanceDirectory.getAllAmbulances()) {
            GridNavigator.advance(ambulance);
        }

        for (final PatientInfo p : patientDirectory.all()) {
            if (p.isBoarded()) {
                ambulanceDirectory.getAmbulance(p.boardedByAmbulance())
                        .ifPresent(amb -> p.updatePosition(amb.getPosition()));
            }
        }
    }

    public synchronized Optional<AmbulanceInfo> findNearestFreeAmbulance(final Position targetPosition) {
        return ambulanceDirectory.findNearestAvailable(targetPosition);
    }

    public synchronized Optional<AmbulanceInfo> getAmbulance(final String id) {
        return ambulanceDirectory.getAmbulance(id);
    }

    public synchronized List<AmbulanceInfo> getAllAmbulances() {
        return ambulanceDirectory.getAllAmbulances();
    }

    public synchronized void boardPatient(final String patientId, final String ambulanceId) {
        final Optional<AmbulanceInfo> ambOpt = ambulanceDirectory.getAmbulance(ambulanceId);
        patientDirectory.find(patientId).ifPresent(p -> {
            p.boardAmbulance(ambulanceId);
            ambOpt.ifPresent(amb -> p.updatePosition(amb.getPosition()));
        });
    }

    public synchronized void dropOffPatient(final String patientId, final Position hospitalPosition) {
        patientDirectory.find(patientId).ifPresent(p -> {
            p.disembark();
            if (hospitalPosition != null) {
                p.updatePosition(hospitalPosition);
            }
        });
    }
}