package remotecare.env;

import alice.tuprolog.Int;
import alice.tuprolog.Prolog;
import alice.tuprolog.SolveInfo;
import alice.tuprolog.Struct;
import alice.tuprolog.Term;
import alice.tuprolog.Theory;
import alice.tuprolog.Var;
import remotecare.model.patient.RiskLevel;

import java.io.File;
import java.io.FileInputStream;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Wraps the tuProlog engine used for clinical reasoning (risk evaluation and care plan queries).
 *
 * The engine is shared between the clock thread and the agent threads, so every call to
 * {@code solve} is serialized by synchronizing on the engine instance.
 */
final class PrologClinicalEngine {

    private static final Logger LOGGER = Logger.getLogger(PrologClinicalEngine.class.getName());

    private Prolog engine;

    PrologClinicalEngine() {
        initialize();
    }

    PrologClinicalEngine(final Prolog existingEngine) { this.engine = existingEngine; }

    Prolog engine() {
        return engine;
    }

    RiskLevel evaluateRisk(final String pathology,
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
                new Int(hr),
                new Int(bp),
                new Int(spO2),
                new Int(glucose),
                new Var("Risk"));

        try {
            synchronized (engine) {
                final SolveInfo info = engine.solve(goal);
                if (info.isSuccess()) {
                    final Term riskTerm = info.getVarValue("Risk");
                    if (riskTerm != null) {
                        return switch (riskTerm.toString().trim().toLowerCase(Locale.ROOT)) {
                            case "red" -> RiskLevel.RED;
                            case "yellow" -> RiskLevel.YELLOW;
                            default -> RiskLevel.GREEN;
                        };
                    }
                }
            }
        } catch (final Exception e) {
            LOGGER.log(Level.WARNING, "Error solving risk evaluation for pathology: " + pathology, e);
        }

        return RiskLevel.GREEN;
    }

    String queryCarePlan(final String patient, final String pathology, final String riskCode) {
        if (engine == null) {
            return "no_engine";
        }
        try {
            final String pAtom = normalizeAtom(patient, "patient");
            final String pathAtom = normalizeAtom(pathology, "unknown");
            final String codeAtom = normalizeAtom(riskCode, "red");
            final String queryStr = "care_plan(" + pAtom + ", " + pathAtom + ", " + codeAtom + ", Plan).";
            synchronized (engine) {
                final SolveInfo info = engine.solve(queryStr);
                if (info.isSuccess()) {
                    return info.getSolution().toString();
                }
            }
        } catch (final Exception e) {
            LOGGER.log(Level.WARNING, "Error solving care plan query", e);
        }
        return "fail";
    }

    private void initialize() {
        try {
            LOGGER.info("Initializing tuProlog engine for clinical reasoning...");
            engine = new Prolog();

            loadTheoryIfPresent(new File("src/main/prolog/strips.pl"), "strips.pl");
            loadTheoryIfPresent(new File("src/main/prolog/remotecare_domain.pl"), "remotecare_domain.pl");
        } catch (final Exception e) {
            LOGGER.log(Level.SEVERE, "Failed to initialize tuProlog theories", e);
        }
    }

    private void loadTheoryIfPresent(final File file, final String label) throws Exception {
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                engine.addTheory(new Theory(in));
            }
            LOGGER.info("Loaded " + label + " successfully.");
        } else {
            LOGGER.warning("Could not find " + label + " at: " + file.getAbsolutePath());
        }
    }

    static String normalizeAtom(final String value, final String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        final String cleaned = value.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return cleaned.isEmpty() ? fallback : cleaned;
    }
}