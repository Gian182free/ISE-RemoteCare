package remotecare.model.doctor;

/**
 * Represents the dynamic state and assignment information of a doctor within
 * the
 * RemoteCare system
 * including availability and assigned patient.
 */
public final class DoctorInfo {

    private final String id;
    private final String hospitalId;
    private boolean available;
    private String assignedPatientId;

    public DoctorInfo(final String id, final String hospitalId) {
        this.id = id;
        this.hospitalId = hospitalId;
        this.available = true;
    }

    public String getId() {
        return id;
    }

    public String getHospitalId() {
        return hospitalId;
    }

    public synchronized boolean isAvailable() {
        return available;
    }

    public synchronized void assignPatient(final String patientId) {
        this.assignedPatientId = patientId;
        this.available = false;
    }

    public synchronized void release() {
        this.assignedPatientId = null;
        this.available = true;
    }

    public synchronized String getAssignedPatientId() {
        return assignedPatientId;
    }
}