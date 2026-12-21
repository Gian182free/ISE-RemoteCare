package remotecare.env;

import jason.NoValueException;
import jason.asSyntax.Literal;
import jason.asSyntax.NumberTerm;
import jason.asSyntax.Structure;
import jason.asSyntax.Term;
import jason.environment.Environment;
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

import java.util.Collection;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

import alice.tuprolog.Prolog;

// Main environment handling the RemoteCare simulation space, agent interaction loops,
// role-based access checks, and the embedded tuProlog engine for clinical planning.
public class RemoteCareEnvironment extends Environment {

    private static final Logger LOGGER = Logger.getLogger(RemoteCareEnvironment.class.getName());
    private static volatile RemoteCareEnvironment instance;

    private static final long DEFAULT_SEED = 108L;
    private static final String DEFAULT_MODE = "telehealth";
    private static final long DEFAULT_PERIOD_MS = 350L;

    private final RbacPolicy rbacPolicy = new RbacPolicy();
    private final AgentSpawner agentSpawner = new AgentSpawner();
    private final AtomicBoolean agentsSpawned = new AtomicBoolean(false);

    private PrologClinicalEngine clinicalEngine;
    private RemoteCareGui gui;
    private VitalSignsSimulator vitalSimulator;

    private long seed = DEFAULT_SEED;
    private String mode = DEFAULT_MODE;
    private long periodMs = DEFAULT_PERIOD_MS;
    private boolean guiRequested = false;

    private Clock clock;
    private ScheduledExecutorService spawnExecutor;
    private GridWorld gridWorld;
    private AgentPerceptionMapper perceptionMapper;
    private volatile boolean stopped = false;

    @Override
    public void init(final String[] args) {
        parseArgs(args);
        instance = this;

        this.clinicalEngine = new PrologClinicalEngine();
        final LoadConfig config = LoadConfig.load();
        this.vitalSimulator = new VitalSignsSimulator(seed);

        for (final var pat : config.getPatients().all()) {
            pat.activate();
            this.vitalSimulator.registerPatient(pat);
            final RiskLevel evaluatedRisk = clinicalEngine.evaluateRisk(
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
            gridWorld.tick(tick);

            if (vitalSimulator != null && gridWorld != null && gridWorld.getPatientDirectory() != null) {
                vitalSimulator.tick(tick, gridWorld.getPatientDirectory().all(), clinicalEngine.engine());
            }

            if (gui != null) {
                gui.refresh();
            }
            informAgsEnvironmentChanged();
        });
        this.clock.start(periodMs);

        scheduleSpawnOnce(config);

        LOGGER.info("RemoteCareEnvironment operational: mode=" + mode
                + " seed=" + seed
                + " period=" + periodMs + "ms"
                + " gui=" + guiRequested);
    }

    private void scheduleSpawnOnce(final LoadConfig config) {
        if (config == null || !agentsSpawned.compareAndSet(false, true)) {
            return;
        }
        this.spawnExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            final Thread t = new Thread(r, "remotecare-spawner");
            t.setDaemon(true);
            return t;
        });
        this.spawnExecutor.schedule(() -> {
            if (stopped) {
                return;
            }
            final var infra = getEnvironmentInfraTier();
            final var rs = infra == null ? null : infra.getRuntimeServices();
            if (rs == null) {
                LOGGER.warning("[AgentSpawner] RuntimeServices not ready yet");
                agentsSpawned.set(false);
                return;
            }
            agentSpawner.spawnFromConfig(rs, config);
        }, 500L, TimeUnit.MILLISECONDS);
    }

    private void parseArgs(final String[] args) {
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
    }

    public static RiskLevel evaluateRiskWithProlog(final Prolog engine,
            final String pathology,
            final int hr,
            final int bp,
            final int spO2,
            final int glucose) {
        if (engine == null) {
            return RiskLevel.GREEN;
        }
        final PrologClinicalEngine tempEngine = new PrologClinicalEngine(engine);
        return tempEngine.evaluateRisk(pathology, hr, bp, spO2, glucose);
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
                handleDropOff(agName, action);
            } else if ("stabilize_patient".equals(functor) && action.getArity() == 1) {
                handleStabilize(agName, action);
            } else if ("derive_care_plan".equals(functor) && action.getArity() == 2) {
                final String patientId = cleanTerm(action.getTerm(0));
                final String pathology = cleanTerm(action.getTerm(1));
                handleDeriveCarePlan(agName, patientId, pathology);
            } else if ("discharge_patient".equals(functor) && action.getArity() == 1) {
                final String patientId = cleanTerm(action.getTerm(0));
                markPatientGreen(patientId);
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

    private void handleDropOff(final String agName, final Structure action) throws NoValueException {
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
    }

    private void handleStabilize(final String agName, final Structure action) {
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
    }

    // Stabilize patient vitals and mark GREEN upon discharge or home arrival
    private void markPatientGreen(final String patientId) {
        if (vitalSimulator == null || gridWorld == null || gridWorld.getPatientDirectory() == null) {
            return;
        }
        gridWorld.getPatientDirectory().find(patientId).ifPresent(pat -> {
            vitalSimulator.stabilizePatient(pat);
            if (gui != null) {
                gui.recordEvent("[ER-DISCHARGE] " + patientId + " stabilized -> GREEN");
            }
        });
    }

    private void handleDeriveCarePlan(final String agName, final String patientId, final String pathology) {
        String risk = "red";
        if (gridWorld != null && gridWorld.getPatientDirectory() != null) {
            for (final PatientInfo pat : gridWorld.getPatientDirectory().all()) {
                if (pat.name().equalsIgnoreCase(patientId) && pat.currentRisk() != null) {
                    risk = pat.currentRisk().name().toLowerCase(Locale.ROOT);
                    break;
                }
            }
        }
        final String resolvedRisk = risk;
        final String planSolution = clinicalEngine.queryCarePlan(patientId, pathology, resolvedRisk);

        LOGGER.info(() -> "[STRIPS] " + agName + " derived care plan for "
                + PrologClinicalEngine.normalizeAtom(patientId, "patient")
                + " (" + PrologClinicalEngine.normalizeAtom(pathology, "unknown")
                + ", " + resolvedRisk + "): " + planSolution);
        if (gui != null) {
            gui.recordEvent("[STRIPS] " + patientId + " (" + resolvedRisk + "): " + planSolution);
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
        if (spawnExecutor != null) {
            spawnExecutor.shutdownNow();
        }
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

    public String queryCarePlan(final String patient, final String pathology, final String code) {
        return clinicalEngine == null ? "no_engine" : clinicalEngine.queryCarePlan(patient, pathology, code);
    }
}