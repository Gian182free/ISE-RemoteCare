package remotecare.env;

import alice.tuprolog.Prolog;
import alice.tuprolog.SolveInfo;
import alice.tuprolog.Struct;
import alice.tuprolog.Theory;
import jason.NoValueException;
import jason.asSyntax.Literal;
import jason.asSyntax.NumberTerm;
import jason.asSyntax.Structure;
import jason.asSyntax.Term;
import jason.environment.Environment;
import jason.runtime.RuntimeServices;
import remotecare.model.clock.Clock;
import remotecare.model.config.LoadConfig;
import remotecare.model.field.GridWorld;
import remotecare.model.general.Position;
import remotecare.model.patient.PatientInfo;
import remotecare.model.patient.RiskLevel;
import remotecare.model.patient.VitalSignsSimulator;
import remotecare.rbac.RbacPolicy;
import remotecare.rbac.Role;
import remotecare.view.RemoteCareGui;

import java.io.File;
import java.io.FileInputStream;
import java.util.Collection;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

// Main environment handling the RemoteCare simulation space, agent interaction loops,
// role-based access checks, and the embedded tuProlog engine for clinical planning.
public class RemoteCareEnvironment extends Environment {

    private static final Logger LOGGER = Logger.getLogger(RemoteCareEnvironment.class.getName());
    private static volatile RemoteCareEnvironment instance;

    private static final long DEFAULT_SEED = 108L;
    private static final String DEFAULT_MODE = "telehealth";
    private static final long DEFAULT_PERIOD_MS = 350L;
    private static final String ASL_BASE_PATH = "src/main/asl/";

    private final RbacPolicy rbacPolicy = new RbacPolicy();

    private Prolog engine;
    private RemoteCareGui gui;
    private VitalSignsSimulator vitalSimulator;

    private long seed = DEFAULT_SEED;
    private String mode = DEFAULT_MODE;
    private long periodMs = DEFAULT_PERIOD_MS;
    private boolean guiRequested = false;

    private Clock clock;
    private GridWorld gridWorld;
    private AgentPerceptionMapper perceptionMapper;
    private LoadConfig pendingConfig;
    private boolean agentsSpawned = false;
    private volatile boolean stopped = false;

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
        this.vitalSimulator = new VitalSignsSimulator(seed);

        for (final var pat : config.getPatients().all()) {
            pat.activate();
            this.vitalSimulator.registerPatient(pat);
            final RiskLevel evaluatedRisk = evaluateRiskWithProlog(
                    engine,
                    pat.pathology(),
                    pat.heartRate(),
                    pat.bloodPressure(),
                    pat.spO2(),
                    pat.glucose());
            pat.updateVitals(
                    pat.heartRate(),
                    pat.bloodPressure(),
                    pat.spO2(),
                    pat.glucose(),
                    evaluatedRisk);
        }

        this.pendingConfig = config;
        this.gridWorld = new GridWorld(config);
        this.perceptionMapper = new AgentPerceptionMapper(config, gridWorld);

        if (guiRequested) {
            this.gui = new RemoteCareGui(config, this.gridWorld);
            this.gui.open();
        }

        this.clock = new Clock();
        this.clock.register(tick -> {
            if (stopped) {
                return;
            }
            if (!agentsSpawned && pendingConfig != null) {
                agentsSpawned = true;
                spawnAgentsFromConfig(pendingConfig);
            }
            gridWorld.tick(tick);

            if (vitalSimulator != null && gridWorld != null && gridWorld.getPatientDirectory() != null) {
                vitalSimulator.tick(tick, gridWorld.getPatientDirectory().all(), engine);
            }

            if (gui != null) {
                gui.refresh();
            }
            informAgsEnvironmentChanged();
        });
        this.clock.start(periodMs);

        final String summary = "RemoteCareEnvironment operational: mode=" + mode
                + " seed=" + seed
                + " period=" + periodMs + "ms"
                + " gui=" + guiRequested;
        LOGGER.info(summary);
    }

    @Override
    public Collection<Literal> getPercepts(final String agName) {
        if (perceptionMapper == null) {
            return java.util.List.of();
        }
        return perceptionMapper.perceptsFor(agName);
    }

    @Override
    public boolean executeAction(final String agName, final Structure action) {
        final String functor = action.getFunctor();
        final Role role = rbacPolicy.resolveRole(agName);

        if (!rbacPolicy.isActionAllowed(agName, functor)) {
            LOGGER.warning(() -> "[RBAC] DENIED action '" + action + "' for agent ["
                    + agName + "] with role " + role);
            if (gui != null) {
                gui.updateAgentActivity(agName, "BLOCKED_RBAC", action.toString());
                gui.recordEvent("[RBAC DENIED] " + agName + " -> " + action);
            }
            return false;
        }

        LOGGER.info(() -> "[RBAC] ALLOWED (" + role + ") execution request from ["
                + agName + "]: " + action);

        if (gui != null) {
            gui.updateAgentActivity(agName, "ACTIVE", action.toString());
            gui.recordEvent(agName + ": " + action);
        }

        boolean success = true;
        try {
            if ("move_to".equals(functor) && action.getArity() == 2) {
                success = handleMoveTo(agName, action);
            } else if ("board_patient".equals(functor) && action.getArity() == 1) {
                final String patientId = cleanTerm(action.getTerm(0));
                gridWorld.boardPatient(patientId, agName);
            } else if ("dropoff_patient".equals(functor) && action.getArity() == 3) {
                final String patientId = cleanTerm(action.getTerm(0));
                final int hx = parseIntTerm(action.getTerm(1));
                final int hy = parseIntTerm(action.getTerm(2));
                final Position dropPos = new Position(hx, hy);
                gridWorld.dropOffPatient(patientId, dropPos);
                if (vitalSimulator != null && gridWorld.getPatientDirectory() != null) {
                    gridWorld.getPatientDirectory().find(patientId).ifPresent(pat -> {
                        if (dropPos.equals(pat.homePosition())) {
                            vitalSimulator.stabilizePatient(pat);
                            gridWorld.getAmbulance(agName).ifPresent(amb -> {
                                amb.clearDestination();
                                amb.setAvailable(true);
                            });
                        }
                    });
                }
            } else if ("stabilize_patient".equals(functor) && action.getArity() == 1) {
                final String patientId = cleanTerm(action.getTerm(0));
                if (vitalSimulator != null && gridWorld != null && gridWorld.getPatientDirectory() != null) {
                    gridWorld.getPatientDirectory().find(patientId).ifPresent(pat -> {
                        vitalSimulator.stabilizePatient(pat);
                        LOGGER.info(() -> "[NURSE-CARE] " + agName + " stabilized " + patientId + " to GREEN");
                        if (gui != null) {
                            gui.recordEvent("[NURSE-CARE] " + agName + " stabilized " + patientId + " -> GREEN");
                        }
                    });
                }
            } else if ("derive_care_plan".equals(functor) && action.getArity() == 2) {
                final String patientId = cleanTerm(action.getTerm(0));
                final String pathology = cleanTerm(action.getTerm(1));
                handleDeriveCarePlan(agName, patientId, pathology);
            }
        } catch (final NoValueException e) {
            LOGGER.log(Level.WARNING, "Invalid numeric argument in action " + action + " from " + agName, e);
            success = false;
        }

        if (success) {
            informAgsEnvironmentChanged();
            if (gui != null) {
                gui.refresh();
            }
        }
        return success;
    }

    private void handleDeriveCarePlan(final String agName, final String patientId, final String pathology) {
        String resolvedRisk = "red";
        if (gridWorld != null && gridWorld.getPatientDirectory() != null) {
            for (final PatientInfo pat : gridWorld.getPatientDirectory().all()) {
                if (pat.name().equalsIgnoreCase(patientId) && pat.currentRisk() != null) {
                    resolvedRisk = pat.currentRisk().name().toLowerCase(Locale.ROOT);
                    break;
                }
            }
        }
        final String riskCode = resolvedRisk;
        final String pAtom = normalizeAtom(patientId, "patient");
        final String pathAtom = normalizeAtom(pathology, "unknown");
        final String planSolution = queryCarePlan(pAtom, pathAtom, riskCode);

        LOGGER.info(() -> "[STRIPS] " + agName + " derived care plan for "
                + pAtom + " (" + pathAtom + ", " + riskCode + "): " + planSolution);
        if (gui != null) {
            gui.recordEvent("[STRIPS] " + pAtom + " (" + riskCode + "): " + planSolution);
        }
    }

    public boolean canAgentAccessData(final String agentName, final String dataScope) {
        final boolean allowed = rbacPolicy.canAccessData(agentName, dataScope);
        if (!allowed) {
            LOGGER.warning(() -> "[RBAC] DENIED data scope '" + dataScope + "' for agent ["
                    + agentName + "] with role " + rbacPolicy.resolveRole(agentName));
        }
        return allowed;
    }

    private static String cleanTerm(final Term term) {
        return term.toString().replace("\"", "").trim();
    }

    private boolean handleMoveTo(final String agName, final Structure action) throws NoValueException {
        final var ambOpt = gridWorld.getAmbulance(agName);
        if (ambOpt.isEmpty()) {
            return false;
        }

        final int rawX = parseIntTerm(action.getTerm(0));
        final int rawY = parseIntTerm(action.getTerm(1));
        final int maxCoord = Math.max(0, gridWorld.getMapSize() - 1);

        final int clampedX = Math.max(0, Math.min(maxCoord, rawX));
        final int clampedY = Math.max(0, Math.min(maxCoord, rawY));

        ambOpt.get().setDestination(new Position(clampedX, clampedY));
        return true;
    }

    private static int parseIntTerm(final Term term) throws NoValueException {
        if (term instanceof NumberTerm nt) {
            return (int) Math.round(nt.solve());
        }
        return Integer.parseInt(term.toString().replace("\"", "").trim());
    }

    @Override
    public void stop() {
        stopped = true;
        if (clock != null) {
            clock.stop();
        }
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

    private void initializePrologEngine() {
        try {
            LOGGER.info("Initializing tuProlog engine for clinical reasoning...");
            engine = new Prolog();

            final File stripsFile = new File("src/main/prolog/strips.pl");
            final File domainFile = new File("src/main/prolog/remotecare_domain.pl");

            if (stripsFile.exists()) {
                engine.addTheory(new Theory(new FileInputStream(stripsFile)));
                LOGGER.info("Loaded strips.pl successfully.");
            } else {
                LOGGER.warning("Could not find strips.pl at: " + stripsFile.getAbsolutePath());
            }

            if (domainFile.exists()) {
                engine.addTheory(new Theory(new FileInputStream(domainFile)));
                LOGGER.info("Loaded remotecare_domain.pl successfully.");
            } else {
                LOGGER.warning("Could not find remotecare_domain.pl at: " + domainFile.getAbsolutePath());
            }
        } catch (final Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to initialize tuProlog theories", e);
        }
    }

    // Evaluates the clinical risk level for a patient based on pathology and vital
    // signs using the tuProlog engine.
    public static RiskLevel evaluateRiskWithProlog(final Prolog engine,
            final String pathology,
            final int hr,
            final int bp,
            final int spO2,
            final int glucose) {
        if (engine == null) {
            return RiskLevel.GREEN;
        }

        final String normPathology = normalizeAtom(pathology, "unknown");
        final Struct goal = new Struct(
                "evaluate_risk",
                new Struct(normPathology),
                new alice.tuprolog.Int(hr),
                new alice.tuprolog.Int(bp),
                new alice.tuprolog.Int(spO2),
                new alice.tuprolog.Int(glucose),
                new alice.tuprolog.Var("Risk"));

        try {
            final SolveInfo info = engine.solve(goal);
            if (info.isSuccess()) {
                final alice.tuprolog.Term riskTerm = info.getVarValue("Risk");
                if (riskTerm != null) {
                    return switch (riskTerm.toString().trim().toLowerCase(Locale.ROOT)) {
                        case "red" -> RiskLevel.RED;
                        case "yellow" -> RiskLevel.YELLOW;
                        default -> RiskLevel.GREEN;
                    };
                }
            }
        } catch (final Exception e) {
            LOGGER.log(Level.WARNING, "Error solving risk evaluation for pathology: " + pathology, e);
        }

        return RiskLevel.GREEN;
    }

    private static String normalizeAtom(final String value, final String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        final String cleaned = value.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return cleaned.isEmpty() ? fallback : cleaned;
    }

    // Spawns dynamic agents once the MAS runtime is active so their architectures
    // and threads attach cleanly to Jason's local infrastructure.
    private void spawnAgentsFromConfig(final LoadConfig config) {
        final RuntimeServices rs = getEnvironmentInfraTier().getRuntimeServices();
        try {
            for (final var amb : config.getAmbulances().getAllAmbulances()) {
                spawnSingleAgent(rs, amb.getId(), "ambulance.asl");
            }
            for (final var hosp : config.getHospitals().all()) {
                spawnSingleAgent(rs, hosp.getId(), "hospital.asl");
            }
            for (final var nurse : config.getNurses().all()) {
                spawnSingleAgent(rs, nurse.getId(), "nurse.asl");
            }
            for (final var doc : config.getDoctors().all()) {
                spawnSingleAgent(rs, doc.getId(), "doctor.asl");
            }
            for (final var pat : config.getPatients().all()) {
                spawnSingleAgent(rs, pat.name(), "patient.asl");
            }
        } catch (final Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to spawn agents dynamically from configuration", e);
        }
    }

    private void spawnSingleAgent(final RuntimeServices rs, final String agentId, final String aslFileName)
            throws Exception {
        final String aslPath = ASL_BASE_PATH + aslFileName;
        rs.createAgent(agentId, aslPath, null, null, null, null, null);
        rs.startAgent(agentId);
        LOGGER.info("Spawned agent: " + agentId + " using " + aslPath);
    }

    // Queries the tuProlog engine for a care plan given patient, pathology, and
    // risk code.
    public String queryCarePlan(final String patient, final String pathology, final String code) {
        if (engine == null) {
            return "no_engine";
        }
        try {
            final String queryStr = "care_plan(" + patient + ", " + pathology + ", " + code + ", Plan).";
            final SolveInfo info = engine.solve(queryStr);
            if (info.isSuccess()) {
                return info.getSolution().toString();
            }
        } catch (final Exception e) {
            LOGGER.log(Level.WARNING, "Error solving care plan query", e);
        }
        return "fail";
    }
}