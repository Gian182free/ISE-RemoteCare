package remotecare.model.patient;

import alice.tuprolog.Prolog;
import remotecare.env.RemoteCareEnvironment;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.logging.Logger;

/**
 * Simulates realistic vital-sign dynamics: predominantly GREEN states with
 * gradual physiological drift, post-stabilization cooldowns, and well-paced
 * YELLOW/RED clinical events across active patients.
 */
public final class VitalSignsSimulator {

    private static final Logger LOGGER = Logger.getLogger(VitalSignsSimulator.class.getName());

    private record Baseline(int hr, int bp, int spO2, int glucose) {
    }

    private static final int DEFAULT_STEP_TICKS = 10;
    private static final int STABILIZATION_COOLDOWN_TICKS = 40;
    private static final int YELLOW_EVENT_CHANCE_PERCENT = 5;
    private static final int RED_EVENT_CHANCE_PERCENT = 1;

    private final Random rng;
    private final int stepTicks;
    private final Map<String, Baseline> baselines = new HashMap<>();
    private final Map<String, Long> cooldownUntilTick = new HashMap<>();

    private long latestTick = 0L;

    public VitalSignsSimulator(final long seed) {
        this(seed, DEFAULT_STEP_TICKS);
    }

    public VitalSignsSimulator(final long seed, final int stepTicks) {
        this.rng = new Random(seed);
        this.stepTicks = Math.max(1, stepTicks);
    }

    public void registerPatient(final PatientInfo patient) {
        if (patient == null || baselines.containsKey(patient.name())) {
            return;
        }
        baselines.put(patient.name(), new Baseline(70, 114, 98, 92));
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
                final int roll = rng.nextInt(100);
                if (roll < RED_EVENT_CHANCE_PERCENT) {
                    eventTag = "RED_EVENT";
                    if (rng.nextBoolean()) {
                        bp = Math.max(bp, 185 + rng.nextInt(8));
                        hr = Math.max(hr, 125 + rng.nextInt(8));
                    } else {
                        spo2 = Math.min(spo2, 86 + rng.nextInt(2));
                        hr = Math.max(hr, 120 + rng.nextInt(6));
                    }
                } else if (roll < RED_EVENT_CHANCE_PERCENT + YELLOW_EVENT_CHANCE_PERCENT) {
                    eventTag = "YELLOW_EVENT";
                    if (rng.nextBoolean()) {
                        bp = Math.max(bp, 145 + rng.nextInt(6));
                        hr = Math.max(hr, 98 + rng.nextInt(5));
                    } else {
                        glucose = Math.min(glucose, 60 + rng.nextInt(6));
                    }
                }
            }

            hr = clamp(hr, 55, 180);
            bp = clamp(bp, 90, 210);
            spo2 = clamp(spo2, 85, 100);
            glucose = clamp(glucose, 55, 250);

            final RiskLevel prevRisk = pat.currentRisk();
            final RiskLevel evaluatedRisk = RemoteCareEnvironment.evaluateRiskWithProlog(
                    prologEngine,
                    pat.pathology(),
                    hr,
                    bp,
                    spo2,
                    glucose);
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
                    final int finalHr = hr;
                    final int finalBp = bp;
                    final int finalSpo2 = spo2;
                    final int finalGlucose = glucose;
                    final String finalTag = eventTag;
                    LOGGER.info(() -> "[VITALS] tick=" + currentTick + " " + pat.name()
                            + " risk " + prevRisk + "->" + newRisk
                            + (finalTag != null ? " [" + finalTag + "]" : "")
                            + " [HR=" + finalHr + ", BP=" + finalBp
                            + ", SpO2=" + finalSpo2 + ", Glu=" + finalGlucose + "]");
                }
            }
        }
        return anyChanged;
    }

    private int gentleStep(final int baseline, final int current, final int maxDelta) {
        final int delta = rng.nextInt(maxDelta * 2 + 1) - maxDelta;
        final int diff = baseline - current;
        final int pull = Math.abs(diff) > 6 ? Integer.compare(diff, 0) : 0;
        return delta + pull;
    }

    private static int clamp(final int value, final int min, final int max) {
        return Math.max(min, Math.min(max, value));
    }
}