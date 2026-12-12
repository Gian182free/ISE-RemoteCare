package remotecare.model.patient;

import remotecare.model.general.Position;

/**
 * Represents the dynamic state, individual baseline, and clinical information of a monitored patient
 * within the RemoteCare system, including vital signs, calculated risk level, and spatial position.
 */
public final class PatientInfo {

    private final String name;
    private final String pathology;

    private final int baselineHeartRate;
    private final int baselineBloodPressure;
    private final int baselineSpO2;
    private final int baselineGlucose;

    private int heartRate;
    private int bloodPressure;
    private int spO2;
    private int glucose;

    private RiskLevel currentRisk;
    private Position position;
    private final Position homePosition;
    private String boardedByAmbulance;

    private boolean active;
    private boolean discharged;
    private String assignedDoctor;

    public PatientInfo(final String name, final String pathology, int hr, int bp, int spO2, int glucose,
            Position position) {
        this.name = name;
        this.pathology = pathology;
        this.baselineHeartRate = hr;
        this.baselineBloodPressure = bp;
        this.baselineSpO2 = spO2;
        this.baselineGlucose = glucose;
        this.heartRate = hr;
        this.bloodPressure = bp;
        this.spO2 = spO2;
        this.glucose = glucose;
        this.currentRisk = RiskLevel.GREEN;
        this.position = position;
        this.homePosition = position;
        this.boardedByAmbulance = null;
    }

    public String name() {
        return name;
    }

    public String pathology() {
        return pathology;
    }

    public int baselineHeartRate() {
        return baselineHeartRate;
    }

    public int baselineBloodPressure() {
        return baselineBloodPressure;
    }

    public int baselineSpO2() {
        return baselineSpO2;
    }

    public int baselineGlucose() {
        return baselineGlucose;
    }

    public synchronized void resetToBaseline() {
        this.heartRate = baselineHeartRate;
        this.bloodPressure = baselineBloodPressure;
        this.spO2 = baselineSpO2;
        this.glucose = baselineGlucose;
        this.currentRisk = RiskLevel.GREEN;
    }

    public synchronized void updateVitals(int hr, int bp, int spO2, int glucose, RiskLevel risk) {
        this.heartRate = hr;
        this.bloodPressure = bp;
        this.spO2 = spO2;
        this.glucose = glucose;
        this.currentRisk = risk;
    }

    public synchronized RiskLevel currentRisk() {
        return currentRisk;
    }

    public synchronized Position position() {
        return position;
    }

    public synchronized void updatePosition(Position position) {
        this.position = position;
    }

    public synchronized int heartRate() {
        return heartRate;
    }

    public synchronized int bloodPressure() {
        return bloodPressure;
    }

    public synchronized int spO2() {
        return spO2;
    }

    public synchronized int glucose() {
        return glucose;
    }

    public synchronized void activate() {
        this.active = true;
    }

    public synchronized boolean isActive() {
        return active;
    }

    public synchronized void assignTo(final String doctor) {
        this.assignedDoctor = doctor;
    }

    public synchronized String assignedDoctor() {
        return assignedDoctor;
    }

    public synchronized boolean isDischarged() {
        return discharged;
    }

    public synchronized void discharge() {
        this.discharged = true;
        this.assignedDoctor = null;
    }

    public Position homePosition() {
        return homePosition;
    }

    public synchronized void boardAmbulance(final String ambulanceId) {
        this.boardedByAmbulance = ambulanceId;
    }

    public synchronized void disembark() {
        this.boardedByAmbulance = null;
    }

    public synchronized String boardedByAmbulance() {
        return boardedByAmbulance;
    }

    public synchronized boolean isBoarded() {
        return boardedByAmbulance != null;
    }
}