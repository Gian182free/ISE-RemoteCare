package remotecare.model.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import remotecare.model.field.GridWorld;
import remotecare.model.general.Position;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * LoadConfig is responsible for loading the simulation configuration from a JSON resource file.
 * It provides default values if the resource is not found or fails to load.
 */
public final class LoadConfig {

    private static final Logger LOGGER = Logger.getLogger(LoadConfig.class.getName());
    private static final String RESOURCE_CONFIG_PATH = "config/default_config.json";

    private final int mapSize;
    private final List<GridWorld.AmbulanceConfig> initialFleet;
    private final List<HospitalConfig> hospitals;
    private final List<NurseConfig> nurses;
    private final List<DoctorConfig> doctors;
    private final List<PatientConfig> patients;

    public LoadConfig(final int mapSize,
                      final List<GridWorld.AmbulanceConfig> initialFleet,
                      final List<HospitalConfig> hospitals,
                      final List<NurseConfig> nurses,
                      final List<DoctorConfig> doctors,
                      final List<PatientConfig> patients) {
        this.mapSize = mapSize;
        this.initialFleet = initialFleet;
        this.hospitals = hospitals != null ? hospitals : List.of();
        this.nurses = nurses != null ? nurses : List.of();
        this.doctors = doctors != null ? doctors : List.of();
        this.patients = patients != null ? patients : List.of();
    }

    public int getMapSize() { return mapSize; }
    public List<GridWorld.AmbulanceConfig> getInitialFleet() { return initialFleet; }
    public List<HospitalConfig> getHospitals() { return hospitals; }
    public List<NurseConfig> getNurses() { return nurses; }
    public List<DoctorConfig> getDoctors() { return doctors; }
    public List<PatientConfig> getPatients() { return patients; }

    // Load configuration from the JSON resource file, falling back to default if necessary.
    public static LoadConfig load() {
        try (final InputStream inputStream = LoadConfig.class.getClassLoader().getResourceAsStream(RESOURCE_CONFIG_PATH)) {
            if (inputStream != null) {
                try (final InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {

                    final Gson gson = new GsonBuilder()
                            .registerTypeAdapter(Position.class, (com.google.gson.JsonDeserializer<Position>) (json, typeOfT, context) -> {
                                final var obj = json.getAsJsonObject();
                                final int x = obj.get("x").getAsInt();
                                final int y = obj.get("y").getAsInt();
                                return new Position(x, y);
                            })
                            .create();

                    final SimulationConfigDto dto = gson.fromJson(reader, SimulationConfigDto.class);
                    if (dto != null) {
                        LOGGER.info("Successfully loaded full scenario configuration from classpath.");
                        return new LoadConfig(
                            dto.mapSize,
                            dto.toAmbulanceConfigs(),
                            dto.toHospitalConfigs(),
                            dto.toNurseConfigs(),
                            dto.toDoctorConfigs(),
                            dto.toPatientConfigs()
                        );
                    }
                }
            }
        } catch (final Exception e) {
            LOGGER.log(Level.WARNING, "Failed to read configuration resource. Falling back to default.", e);
        }
        return loadDefault();
    }

    public static LoadConfig loadDefault() {
        return new LoadConfig(50, List.of(), List.of(), List.of(), List.of(), List.of());
    }

    public record HospitalConfig(String id, Position position) {}
    public record NurseConfig(String id, String hospitalId) {}
    public record DoctorConfig(String id, String hospitalId) {}
    public record PatientConfig(String id, Position position, String urgency) {}

    // Nested DTO classes for JSON deserialization
    private static class SimulationConfigDto {
        private int mapSize;
        private List<AmbulanceDto> fleet;
        private List<HospitalDto> hospitals;
        private List<NurseDto> nurses;
        private List<DoctorDto> doctors;
        private List<PatientDto> patients;

        public List<GridWorld.AmbulanceConfig> toAmbulanceConfigs() {
            if (fleet == null) return List.of();
            return fleet.stream()
                    .map(a -> new GridWorld.AmbulanceConfig(a.id, a.position))
                    .toList();
        }
        public List<HospitalConfig> toHospitalConfigs() {
            if (hospitals == null) return List.of();
            return hospitals.stream().map(h -> new HospitalConfig(h.id, h.position)).toList();
        }
        public List<NurseConfig> toNurseConfigs() {
            if (nurses == null) return List.of();
            return nurses.stream().map(n -> new NurseConfig(n.id, n.hospitalId)).toList();
        }
        public List<DoctorConfig> toDoctorConfigs() {
            if (doctors == null) return List.of();
            return doctors.stream().map(d -> new DoctorConfig(d.id, d.hospitalId)).toList();
        }
        public List<PatientConfig> toPatientConfigs() {
            if (patients == null) return List.of();
            return patients.stream().map(p -> new PatientConfig(p.id, p.position, p.urgency)).toList();
        }
    }

    private static class AmbulanceDto { 
        private String id; 
        private Position position; 
    }
    
    private static class HospitalDto { 
        private String id; 
        private Position position; 
    }
    
    private static class NurseDto { 
        private String id; 
        private String hospitalId; 
    }
    
    private static class DoctorDto { 
        private String id; 
        private String hospitalId; 
    }
    
    private static class PatientDto { 
        private String id; 
        private Position position; 
        private String urgency; 
    }
}