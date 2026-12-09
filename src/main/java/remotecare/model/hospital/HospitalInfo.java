package remotecare.model.hospital;

import remotecare.model.general.Position;

/**
 * Represents the static information of a hospital within the RemoteCare system,
 * including its unique identifier, geographic position, capacity and current active admissions.
 */
public final class HospitalInfo {

    public static final int DEFAULT_MAX_CAPACITY = 3;

    private final String id;
    private final Position position;
    private final int maxCapacity;
    private int activeAdmissions;

    public HospitalInfo(final String id, final Position position) {
        this(id, position, DEFAULT_MAX_CAPACITY);
    }

    public HospitalInfo(final String id, final Position position, final int maxCapacity) {
        if (maxCapacity <= 0) {
            throw new IllegalArgumentException("maxCapacity must be positive");
        }
        this.id = id;
        this.position = position;
        this.maxCapacity = maxCapacity;
        this.activeAdmissions = 0;
    }

    public String getId() {
        return id;
    }

    public Position getPosition() {
        return position;
    }

    public int getMaxCapacity() {
        return maxCapacity;
    }

    public synchronized int getActiveAdmissions() {
        return activeAdmissions;
    }

    public synchronized int getAvailableBeds() {
        return Math.max(0, maxCapacity - activeAdmissions);
    }

    public synchronized boolean hasAvailableCapacity() {
        return activeAdmissions < maxCapacity;
    }

    public synchronized boolean tryAdmit() {
        if (activeAdmissions >= maxCapacity) {
            return false;
        }
        activeAdmissions++;
        return true;
    }

    public synchronized void incrementAdmissions() {
        tryAdmit();
    }

    public synchronized void decrementAdmissions() {
        if (this.activeAdmissions > 0) {
            this.activeAdmissions--;
        }
    }
}