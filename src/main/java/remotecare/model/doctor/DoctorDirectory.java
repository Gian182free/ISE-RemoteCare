package remotecare.model.doctor;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

// Represents a directory of doctors, providing methods to register, find, and retrieve doctors by hospital or as a collection.
public final class DoctorDirectory {

    private final Map<String, DoctorInfo> doctors = new ConcurrentHashMap<>();

    public void register(final DoctorInfo doctor) {
        if (doctor != null) {
            doctors.put(doctor.getId(), doctor);
        }
    }

    public Optional<DoctorInfo> find(final String id) {
        return Optional.ofNullable(doctors.get(id));
    }

    public Collection<DoctorInfo> all() {
        return doctors.values();
    }

    public List<DoctorInfo> byHospital(final String hospitalId) {
        return doctors.values().stream()
                .filter(d -> d.getHospitalId().equals(hospitalId))
                .toList();
    }
}