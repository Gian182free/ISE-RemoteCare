package remotecare.model.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import remotecare.model.ambulance.AmbulanceDirectory;
import remotecare.model.ambulance.AmbulanceInfo;
import remotecare.model.doctor.DoctorDirectory;
import remotecare.model.doctor.DoctorInfo;
import remotecare.model.general.Position;
import remotecare.model.hospital.HospitalDirectory;
import remotecare.model.hospital.HospitalInfo;
import remotecare.model.nurse.NurseDirectory;
import remotecare.model.nurse.NurseInfo;
import remotecare.model.patient.PatientDirectory;
import remotecare.model.patient.PatientInfo;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Loads the simulation configuration from JSON and initializes the
 * corresponding domain directories.
 * Supports overriding the classpath resource path via the
 * {@code remotecare.config} system property.
 */
public final class LoadConfig {

    private static final Logger LOGGER = Logger.getLogger(LoadConfig.class.getName());
    private static final String DEFAULT_CONFIG_PATH = "config/default_config.json";
    private static final String CONFIG_PROPERTY = "remotecare.config";

    private final int mapSize;
    private final AmbulanceDirectory ambulances;
    private final PatientDirectory patients;
    private final HospitalDirectory hospitals;
    private final NurseDirectory nurses;
    private final DoctorDirectory doctors;

    /**
     * Initializes the configuration with the specified parameters.
     *
     * @param mapSize    the size of the grid world
     * @param ambulances the directory of ambulances
     * @param patients   the directory of patients
     * @param hospitals  the directory of hospitals
     * @param nurses     the directory of nurses
     * @param doctors    the directory of doctors
     */
    public LoadConfig(final int mapSize,
            final AmbulanceDirectory ambulances,
            final PatientDirectory patients,
            final HospitalDirectory hospitals,
            final NurseDirectory nurses,
            final DoctorDirectory doctors) {
        this.mapSize = mapSize;
        this.ambulances = ambulances != null ? ambulances : new AmbulanceDirectory();
        this.patients = patients != null ? patients : new PatientDirectory();
        this.hospitals = hospitals != null ? hospitals : new HospitalDirectory();
        this.nurses = nurses != null ? nurses : new NurseDirectory();
        this.doctors = doctors != null ? doctors : new DoctorDirectory();
    }

    public int getMapSize() {
        return mapSize;
    }

    public AmbulanceDirectory getAmbulances() {
        return ambulances;
    }

    public PatientDirectory getPatients() {
        return patients;
    }

    public HospitalDirectory getHospitals() {
        return hospitals;
    }

    public NurseDirectory getNurses() {
        return nurses;
    }

    public DoctorDirectory getDoctors() {
        return doctors;
    }

    public static LoadConfig load() {
        final String configuredPath = System.getProperty(CONFIG_PROPERTY, DEFAULT_CONFIG_PATH);
        return load(configuredPath);
    }

    public static LoadConfig load(final String resourcePath) {
        final String targetPath = (resourcePath == null || resourcePath.isBlank())
                ? DEFAULT_CONFIG_PATH
                : resourcePath.trim();

        try (final InputStream in = LoadConfig.class.getClassLoader().getResourceAsStream(targetPath)) {
            if (in != null) {
                try (final InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    final Gson gson = buildGson();
                    final JsonObject root = new JsonParser().parse(reader).getAsJsonObject();

                    final int mapSize = root.has("mapSize") ? root.get("mapSize").getAsInt() : 50;

                    final AmbulanceDirectory ambDir = new AmbulanceDirectory();
                    final List<AmbulanceInfo> fleetList = deserializeList(gson, root, "fleet",
                            new TypeToken<List<AmbulanceInfo>>() {
                            }.getType());
                    fleetList.forEach(ambDir::registerAmbulance);

                    final PatientDirectory patDir = new PatientDirectory();
                    final List<PatientInfo> patientList = deserializeList(gson, root, "patients",
                            new TypeToken<List<PatientInfo>>() {
                            }.getType());
                    patientList.forEach(patDir::register);

                    final HospitalDirectory hospDir = new HospitalDirectory();
                    final List<HospitalInfo> hospitalList = deserializeList(gson, root, "hospitals",
                            new TypeToken<List<HospitalInfo>>() {
                            }.getType());
                    hospitalList.forEach(hospDir::register);

                    final NurseDirectory nurseDir = new NurseDirectory();
                    final List<NurseInfo> nurseList = deserializeList(gson, root, "nurses",
                            new TypeToken<List<NurseInfo>>() {
                            }.getType());
                    nurseList.forEach(nurseDir::register);

                    final DoctorDirectory docDir = new DoctorDirectory();
                    final List<DoctorInfo> doctorList = deserializeList(gson, root, "doctors",
                            new TypeToken<List<DoctorInfo>>() {
                            }.getType());
                    doctorList.forEach(docDir::register);

                    LOGGER.info("Successfully loaded scenario configuration from " + targetPath);
                    return new LoadConfig(mapSize, ambDir, patDir, hospDir, nurseDir, docDir);
                }
            } else {
                LOGGER.severe("Configuration resource '" + targetPath
                        + "' not found on the classpath: using an EMPTY scenario.");
            }
        } catch (final Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to read configuration resource '" + targetPath
                    + "': using an EMPTY scenario.", e);
        }
        return loadDefault();
    }

    public static LoadConfig loadDefault() {
        return new LoadConfig(
                50,
                new AmbulanceDirectory(),
                new PatientDirectory(),
                new HospitalDirectory(),
                new NurseDirectory(),
                new DoctorDirectory());
    }

    private static Gson buildGson() {
        return new GsonBuilder()
                .registerTypeAdapter(Position.class, (JsonDeserializer<Position>) (json, type, ctx) -> {
                    final JsonObject obj = json.getAsJsonObject();
                    return new Position(obj.get("x").getAsInt(), obj.get("y").getAsInt());
                })
                .registerTypeAdapter(AmbulanceInfo.class, (JsonDeserializer<AmbulanceInfo>) (json, type, ctx) -> {
                    final JsonObject obj = json.getAsJsonObject();
                    final String id = obj.get("id").getAsString();
                    final Position pos = ctx.deserialize(obj.get("position"), Position.class);
                    return new AmbulanceInfo(id, pos);
                })
                .registerTypeAdapter(HospitalInfo.class, (JsonDeserializer<HospitalInfo>) (json, type, ctx) -> {
                    final JsonObject obj = json.getAsJsonObject();
                    final String id = obj.get("id").getAsString();
                    final Position pos = ctx.deserialize(obj.get("position"), Position.class);
                    final int maxCap = obj.has("maxCapacity")
                            ? obj.get("maxCapacity").getAsInt()
                            : (obj.has("capacity")
                                    ? obj.get("capacity").getAsInt()
                                    : HospitalInfo.DEFAULT_MAX_CAPACITY);
                    return new HospitalInfo(id, pos, maxCap);
                })
                .registerTypeAdapter(NurseInfo.class, (JsonDeserializer<NurseInfo>) (json, type, ctx) -> {
                    final JsonObject obj = json.getAsJsonObject();
                    final String id = obj.get("id").getAsString();
                    final String hospitalId = obj.get("hospitalId").getAsString();
                    return new NurseInfo(id, hospitalId);
                })
                .registerTypeAdapter(DoctorInfo.class, (JsonDeserializer<DoctorInfo>) (json, type, ctx) -> {
                    final JsonObject obj = json.getAsJsonObject();
                    final String id = obj.get("id").getAsString();
                    final String hospitalId = obj.get("hospitalId").getAsString();
                    return new DoctorInfo(id, hospitalId);
                })
                .registerTypeAdapter(PatientInfo.class, (JsonDeserializer<PatientInfo>) (json, type, ctx) -> {
                    final JsonObject obj = json.getAsJsonObject();
                    final String name = obj.get("id").getAsString();
                    final String pathology = obj.get("pathology").getAsString();
                    final int hr = obj.has("heartRate") ? obj.get("heartRate").getAsInt() : obj.get("hr").getAsInt();
                    final int bp = obj.has("bloodPressure") ? obj.get("bloodPressure").getAsInt()
                            : obj.get("bp").getAsInt();
                    final int spO2 = obj.get("spO2").getAsInt();
                    final int glucose = obj.get("glucose").getAsInt();
                    final Position pos = ctx.deserialize(obj.get("position"), Position.class);
                    return new PatientInfo(name, pathology, hr, bp, spO2, glucose, pos);
                })
                .create();
    }

    private static <T> List<T> deserializeList(final Gson gson,
            final JsonObject root,
            final String key,
            final Type listType) {
        final JsonElement el = root.get(key);
        if (el == null || !el.isJsonArray()) {
            return List.of();
        }
        final List<T> parsed = gson.fromJson(el, listType);
        return parsed != null ? parsed : List.of();
    }
}