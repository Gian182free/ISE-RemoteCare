package remotecare.env;

import jason.environment.Environment;
import jason.runtime.RuntimeServices;
import remotecare.model.config.LoadConfig;
import remotecare.model.field.GridWorld;
import remotecare.view.RemoteCareGui;
import alice.tuprolog.Prolog;
import alice.tuprolog.SolveInfo;

import java.util.Collection;
import java.util.List;
import java.util.logging.Logger;
import java.util.logging.Level;
import java.io.File;

import jason.asSyntax.Literal;
import jason.asSyntax.Structure;

// Main environment handling the RemoteCare simulation space, agent interaction loops,
// and the embedded tuProlog engine for automated clinical planning.
public class RemoteCareEnvironment extends Environment {

    private static final Logger LOGGER = Logger.getLogger(RemoteCareEnvironment.class.getName());
    private static volatile RemoteCareEnvironment instance;

    private Prolog engine;

    // Clean default configuration constants
    private static final long DEFAULT_SEED = 2026L;
    private static final String DEFAULT_MODE = "telehealth";
    private static final long DEFAULT_PERIOD_MS = 500L;

    private long seed = DEFAULT_SEED;
    private String mode = DEFAULT_MODE;
    private long periodMs = DEFAULT_PERIOD_MS;
    private boolean guiRequested = false;

    private GridWorld gridWorld;
    private boolean stopped = false;
    

    @Override
    public void init(final String[] args) {
        for (final String arg : args == null ? new String[0] : args) {
            if (arg.startsWith("seed=")) {
                seed = Long.parseLong(arg.substring("seed=".length()));
            } else if (arg.startsWith("mode=")) {
                mode = arg.substring("mode=".length());
            } else if (arg.startsWith("period=")) {
                periodMs = Long.parseLong(arg.substring("period=".length()));
            } else if (arg.equals("gui")) {
                guiRequested = true;
            }
        }

        instance = this;

        initializePrologEngine();

        final LoadConfig config = LoadConfig.load();
        this.gridWorld = new GridWorld(config.getMapSize(), config.getInitialFleet());
        spawnAgentsFromConfig(config);

        if (guiRequested) {
            RemoteCareGui window = new RemoteCareGui(config);
            window.open();
        }

        final String summary = "RemoteCareEnvironment operational: mode=" + mode + " seed=" + seed + " period=" + periodMs + "ms gui=" + guiRequested;
        LOGGER.info(summary);
    }

    @Override
    public Collection<Literal> getPercepts(final String agName) {
        return List.of();
    }

    @Override
    public boolean executeAction(final String agName, final Structure action) {
        LOGGER.info(() -> "Execution request from [" + agName + "]: " + action);
        
        boolean success = true; 
        if (success) {
            informAgsEnvironmentChanged();
        }
        return success;
    }

    @Override
    public void stop() {
        stopped = true;
        instance = null;
        super.stop();
    }

    public static RemoteCareEnvironment getInstance() {
        return instance;
    }

    public long getSeed() {
        return seed;
    }

    public String getMode() {
        return mode;
    }

    /**
     * Returns the period in milliseconds for the environment's main loop.
     * This value can be used to control the simulation speed or tick rate.
     *
     * @return The period in milliseconds.
     */
    private void initializePrologEngine() {
        try {
            LOGGER.info("Initializing tuProlog engine for clinical reasoning...");
            engine = new alice.tuprolog.Prolog();
            
            File stripsFile = new java.io.File("src/main/prolog/strips.pl");
            File domainFile = new java.io.File("src/main/prolog/remotecare_domain.pl");
            
            if (stripsFile.exists()) {
                engine.addTheory(new alice.tuprolog.Theory(new java.io.FileInputStream(stripsFile)));
                LOGGER.info("Loaded strips.pl successfully.");
            } else {
                LOGGER.warning("Could not find strips.pl at: " + stripsFile.getAbsolutePath());
            }
            
            if (domainFile.exists()) {
                engine.addTheory(new alice.tuprolog.Theory(new java.io.FileInputStream(domainFile)));
                LOGGER.info("Loaded remotecare_doman.pl successfully.");
            } else {
                LOGGER.warning("Could not find remotecare_doman.pl at: " + domainFile.getAbsolutePath());
            }

        } catch (final Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to initialize tuProlog theories", e);
        }
    }

    /**
     * Spawns agents dynamically based on the provided configuration.
     * This method iterates through the initial fleet, hospitals, nurses, doctors, and patients,
     * creating corresponding agents in the environment.
     *
     * @param config The configuration object containing agent definitions.
     */
    private void spawnAgentsFromConfig(LoadConfig config) {
        final RuntimeServices rs = getEnvironmentInfraTier().getRuntimeServices();
        try {
            for (var amb : config.getInitialFleet()) {
                rs.createAgent(amb.id(), amb.id(), "ambulance.asl", null, null, null, null);
                LOGGER.info("Spawned ambulance agent: " + amb.id());
            }

            for (var hosp : config.getHospitals()) {
                rs.createAgent(hosp.id(), hosp.id(), "hospital.asl", null, null, null, null);
                LOGGER.info("Spawned hospital agent: " + hosp.id());
            }

            for (var nurse : config.getNurses()) {
                rs.createAgent(nurse.id(), nurse.id(), "nurse.asl", null, null, null, null);
                LOGGER.info("Spawned nurse agent: " + nurse.id());
            }

            for (var doc : config.getDoctors()) {
                rs.createAgent(doc.id(), doc.id(), "doctor.asl", null, null, null, null);
                LOGGER.info("Spawned doctor agent: " + doc.id());
            }

            for (var pat : config.getPatients()) {
                rs.createAgent(pat.id(), pat.id(), "patient.asl", null, null, null, null);
                LOGGER.info("Spawned patient agent: " + pat.id());
            }

        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to spawn agents dynamically from configuration", e);
        }
    }

    /**
     * Queries the tuProlog engine for a care plan based on the given patient, pathology, and code.
     * Returns the care plan as a string if successful, or an error message if the query fails.
     *
     * @param patient  The identifier of the patient.
     * @param pathology The medical condition or pathology of the patient.
     * @param code      The specific code related to the care plan.
     * @return A string representation of the care plan or an error message.
     */
    public String queryCarePlan(String patient, String pathology, String code) {
        if (engine == null) {
            return "no_engine";
        }
        try {
            String queryStr = "care_plan(" + patient + ", " + pathology + ", " + code + ", Plan).";
            SolveInfo info = engine.solve(queryStr);
            if (info.isSuccess()) {
                return info.getSolution().toString();
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Error solving care plan query", e);
        }
        return "fail";
    }
}