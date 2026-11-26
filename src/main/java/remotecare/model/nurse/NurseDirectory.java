package remotecare.model.nurse;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Represents a directory of nurses, providing methods to register, find,
 * and retrieve nurses by hospital or as a collection.
 */
public final class NurseDirectory {

    private final Map<String, NurseInfo> nurses = new ConcurrentHashMap<>();

    public void register(final NurseInfo nurse) {
        if (nurse != null) {
            nurses.put(nurse.getId(), nurse);
        }
    }

    public Optional<NurseInfo> find(final String id) {
        return Optional.ofNullable(nurses.get(id));
    }

    public Collection<NurseInfo> all() {
        return nurses.values();
    }

    public List<NurseInfo> byHospital(final String hospitalId) {
        return nurses.values().stream()
                .filter(n -> n.getHospitalId().equals(hospitalId))
                .toList();
    }
}