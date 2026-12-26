package remotecare.model.patient;

import alice.tuprolog.Number;
import alice.tuprolog.Prolog;
import alice.tuprolog.SolveInfo;
import remotecare.env.RemoteCareEnvironment;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Simulates gradual vital-sign drift and clinical events with a steady
 * physiological baseline, post-stabilization cooldown, and infrequent RED
 * spikes.
 */
public final class VitalSignsSimulator {

    private static final Logger LOGGER = Logger.getLogger(VitalSignsSimulator.class.getName());

    private record Baseline(int hr, int bp, int spO2, int glucose) {
    }

    private static final int DEFAULT_STEP_TICKS = 10;
    private static final int STABILIZATION_COOLDOWN_TICKS = 100;
    // Every step rolls a number in [0, EVENT_ROLL_BOUND): 1/200 = 0.5% RED event, 8/200 = 4% YELLOW event
    private static final int EVENT_ROLL_BOUND = 200;
    private static final int RED_EVENT_ROLLS = 1;
    private static final int YELLOW_EVENT_ROLLS = 8;
    private static final int DRIFT_PULL_DEADBAND = 6;

    // Default steady baseline for patients after stabilization
    private static final Baseline STEADY_BASELINE = new Baseline(72, 118, 98, 92);

    private final Random rng;
    private final int stepTicks;
    private final Map<String, Baseline> baselines = new ConcurrentHashMap<>();
    private final Map<String, Long> cooldownUntilTick = new ConcurrentHashMap<>();
    private final Map<String, int[]> boundsCache = new ConcurrentHashMap<>();

    private volatile long latestTick = 0L;

    public VitalSignsSimulator(final long seed) {
        this(seed, DEFAULT_STEP_TICKS);
    }

    public VitalSignsSimulator(final long seed, final int stepTicks) {
        this.rng = new Random(seed);
        this.stepTicks = Math.max(1, stepTicks);
    }

    /** Registers the patient with a steady recovery baseline, keeping the vitals from the configuration. */
    public void registerPatient(final PatientInfo patient) {
        if (patient != null) {
            baselines.putIfAbsent(patient.name(), STEADY_BASELINE);
        }
    }

    public void stabilizePatient(final PatientInfo patient) {
        if (patient == null) {
            return;
        }
        registerPatient(patient);
        final Baseline base = baselines.get(patient.name());
        patient.updateVitals(base.hr(), base.bp(), base.spO2(), base.glucose(), RiskLevel.GREEN);
        if (latestTick > 0L) {
            cooldownUntilTick.put(patient.name(), latestTick + STABILIZATION_COOLDOWN_TICKS);
        }
    }

    /**
     * Advances the simulation, updating patient vitals and risk levels based on drift, random
     * events and the Prolog risk evaluation.
     *
     * @return true if at least one patient changed
     */
    public boolean tick(final long currentTick, final Iterable<PatientInfo> patients, final Prolog prologEngine) {
        if (currentTick > 0L) {
            latestTick = currentTick;
        }
        if (currentTick <= 0 || currentTick % stepTicks != 0 || patients == null) {
            return false;
        }

        boolean anyChanged = false;
        for (final PatientInfo pat : patients) {
            if (!pat.isActive() || pat.isBoarded()) {
                continue;
            }
            registerPatient(pat);
            final Baseline base = baselines.get(pat.name());
            final boolean inCooldown = currentTick < cooldownUntilTick.getOrDefault(pat.name(), 0L);

            int hr = pat.heartRate() + gentleStep(base.hr(), pat.heartRate(), 1);
            int bp = pat.bloodPressure() + gentleStep(base.bp(), pat.bloodPressure(), 2);
            int spo2 = pat.spO2() + gentleStep(base.spO2(), pat.spO2(), 1);
            int glucose = pat.glucose() + gentleStep(base.glucose(), pat.glucose(), 3);

            String eventTag = null;
            if (!inCooldown) {
                final int roll = rng.nextInt(EVENT_ROLL_BOUND);
                if (roll < RED_EVENT_ROLLS) {
                    eventTag = "RED_EVENT";
                    final int tHr = queryInt(prologEngine, "red_trigger(hr, V).", 125);
                    final int tBp = queryInt(prologEngine, "red_trigger(bp, V).", 185);
                    final int tSpo2 = queryInt(prologEngine, "red_trigger(spo2_max, V).", 87);
                    if (rng.nextBoolean()) {
                        bp = Math.max(bp, tBp + rng.nextInt(8));
                        hr = Math.max(hr, tHr + rng.nextInt(8));
                    } else {
                        spo2 = Math.min(spo2, tSpo2 - rng.nextInt(2));
                        hr = Math.max(hr, tHr + rng.nextInt(6));
                    }
                } else if (roll < RED_EVENT_ROLLS + YELLOW_EVENT_ROLLS) {
                    eventTag = "YELLOW_EVENT";
                    final int tHr = queryInt(prologEngine, "yellow_trigger(hr, V).", 98);
                    final int tBp = queryInt(prologEngine, "yellow_trigger(bp, V).", 145);
                    final int tGlu = queryInt(prologEngine, "yellow_trigger(glucose_max, V).", 65);
                    if (rng.nextBoolean()) {
                        bp = Math.max(bp, tBp + rng.nextInt(6));
                        hr = Math.max(hr, tHr + rng.nextInt(5));
                    } else {
                        glucose = Math.min(glucose, tGlu - rng.nextInt(5));
                    }
                }
            }

            hr = clampToProlog(prologEngine, "hr", hr, 55, 180);
            bp = clampToProlog(prologEngine, "bp", bp, 90, 210);
            spo2 = clampToProlog(prologEngine, "spo2", spo2, 85, 100);
            glucose = clampToProlog(prologEngine, "glucose", glucose, 55, 250);

            final RiskLevel prevRisk = pat.currentRisk();
            final RiskLevel evaluatedRisk = RemoteCareEnvironment.evaluateRiskWithProlog(
                    prologEngine, pat.pathology(), hr, bp, spo2, glucose);
            final RiskLevel newRisk = (prevRisk == RiskLevel.RED && evaluatedRisk != RiskLevel.RED)
                    ? RiskLevel.RED
                    : evaluatedRisk;

            if (hr != pat.heartRate()
                    || bp != pat.bloodPressure()
                    || spo2 != pat.spO2()
                    || glucose != pat.glucose()
                    || newRisk != prevRisk) {
                pat.updateVitals(hr, bp, spo2, glucose, newRisk);
                anyChanged = true;

                if (newRisk != prevRisk || eventTag != null) {
                    final int fHr = hr;
                    final int fBp = bp;
                    final int fSpo2 = spo2;
                    final int fGlu = glucose;
                    final String fTag = eventTag;
                    LOGGER.info(() -> "[VITALS] tick=" + currentTick + " " + pat.name()
                            + " risk " + prevRisk + "->" + newRisk
                            + (fTag != null ? " [" + fTag + "]" : "")
                            + " [HR=" + fHr + ", BP=" + fBp
                            + ", SpO2=" + fSpo2 + ", Glu=" + fGlu + "]");
                }
            }
        }
        return anyChanged;
    }

    private int clampToProlog(final Prolog engine, final String metric, final int value,
            final int defaultMin, final int defaultMax) {
        // The bounds are static Prolog facts: query them once per metric instead of at every step
        final int[] bounds = boundsCache.computeIfAbsent(metric, m -> new int[] {
                queryInt(engine, "vital_bounds(" + m + ", V, _).", defaultMin),
                queryInt(engine, "vital_bounds(" + m + ", _, V).", defaultMax)});
        return Math.max(bounds[0], Math.min(bounds[1], value));
    }

    private int queryInt(final Prolog engine, final String goal, final int fallback) {
        if (engine == null) {
            return fallback;
        }
        try {
            synchronized (engine) {
                final SolveInfo info = engine.solve(goal);
                if (info.isSuccess() && info.getVarValue("V") instanceof Number num) {
                    return num.intValue();
                }
            }
        } catch (final Exception e) {
            LOGGER.log(Level.FINE, "Prolog query failed, using fallback value: " + goal, e);
        }
        return fallback;
    }

    private int gentleStep(final int baseline, final int current, final int maxDelta) {
        final int delta = rng.nextInt(maxDelta * 2 + 1) - maxDelta;
        final int diff = baseline - current;
        final int pull = Math.abs(diff) > DRIFT_PULL_DEADBAND ? Integer.compare(diff, 0) : 0;
        return delta + pull;
    }
}