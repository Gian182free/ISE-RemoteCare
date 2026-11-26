package remotecare.model.hospital;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Represents a directory of hospitals, providing methods to register, find, and
 * retrieve hospitals.
 */
public final class HospitalDirectory {

    private final Map<String, HospitalInfo> hospitals = new ConcurrentHashMap<>();

    public void register(final HospitalInfo hospital) {
        if (hospital != null) {
            hospitals.put(hospital.getId(), hospital);
        }
    }

    public Optional<HospitalInfo> find(final String id) {
        return Optional.ofNullable(hospitals.get(id));
    }

    public Collection<HospitalInfo> all() {
        return hospitals.values();
    }
}