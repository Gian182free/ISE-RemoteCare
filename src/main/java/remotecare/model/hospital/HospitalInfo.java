package remotecare.model.hospital;

import remotecare.model.general.Position;

/**
 * Represents the static information of a hospital within the RemoteCare system,
 * including its unique identifier, geographic position, and current active admissions.
 */
public final class HospitalInfo {

    private final String id;
    private final Position position;
    private int activeAdmissions;

    public HospitalInfo(final String id, final Position position) {
        this.id = id;
        this.position = position;
        this.activeAdmissions = 0;
    }

    public String getId() {
        return id;
    }

    public Position getPosition() {
        return position;
    }

    public synchronized int getActiveAdmissions() {
        return activeAdmissions;
    }

    public synchronized void incrementAdmissions() {
        this.activeAdmissions++;
    }

    public synchronized void decrementAdmissions() {
        if (this.activeAdmissions > 0) {
            this.activeAdmissions--;
        }
    }
}