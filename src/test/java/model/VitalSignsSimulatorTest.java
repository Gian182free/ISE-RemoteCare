package model;

import alice.tuprolog.Prolog;
import alice.tuprolog.Theory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import remotecare.model.general.Position;
import remotecare.model.patient.PatientInfo;
import remotecare.model.patient.RiskLevel;
import remotecare.model.patient.VitalSignsSimulator;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VitalSignsSimulatorTest {

    private static final Path DOMAIN_THEORY = Path.of("src/main/prolog/remotecare_domain.pl");

    private Prolog prologEngine;

    @BeforeEach
    void setUp() throws Exception {
        prologEngine = new Prolog();
        // No silent fallback: if the theory cannot be loaded the tests must fail,
        // otherwise they would only exercise the default values hard-coded in the simulator.
        try (InputStream stream = Files.newInputStream(DOMAIN_THEORY)) {
            prologEngine.addTheory(new Theory(stream));
        }
    }

    @Test
    void doesNotAdvanceOutsideStepTicksOrWithNullPatients() {
        VitalSignsSimulator sim = new VitalSignsSimulator(2026L, 10);
        PatientInfo patient = activePatient("patient_201", "routine_check", 70, 114, 98, 92, RiskLevel.GREEN);

        assertFalse(sim.tick(0L, List.of(patient), prologEngine));
        assertFalse(sim.tick(5L, List.of(patient), prologEngine));
        assertFalse(sim.tick(10L, null, prologEngine));
    }

    @Test
    void skipsInactiveAndBoardedPatients() {
        VitalSignsSimulator sim = new VitalSignsSimulator(2026L, 1);

        PatientInfo inactive = new PatientInfo("patient_inactive", "routine_check", 70, 114, 98, 92,
                new Position(10, 10));
        inactive.updateVitals(70, 114, 98, 92, RiskLevel.GREEN);

        PatientInfo boarded = activePatient("patient_boarded", "cardiac_arrest", 154, 190, 87, 112, RiskLevel.RED);
        boarded.boardAmbulance("ambulance_101");

        boolean changed = sim.tick(1L, List.of(inactive, boarded), prologEngine);

        assertFalse(changed);
        assertEquals(70, inactive.heartRate());
        assertEquals(RiskLevel.RED, boarded.currentRisk());
        assertEquals(154, boarded.heartRate());
    }

    @Test
    void preservesRedRiskWhenEvaluatedLowerBeforeResolution() {
        VitalSignsSimulator sim = new VitalSignsSimulator(2026L, 1);
        PatientInfo patient = activePatient("patient_202", "cardiac_arrest", 70, 114, 98, 92, RiskLevel.RED);

        boolean changed = sim.tick(1L, List.of(patient), prologEngine);

        assertTrue(changed);
        assertEquals(RiskLevel.RED, patient.currentRisk());
    }

    @Test
    void stabilizingPatientDuringCooldownDoesNotResetCooldown() {
        VitalSignsSimulator sim = new VitalSignsSimulator(2026L, 10);
        PatientInfo patient = activePatient("patient_203", "hypertension", 120, 165, 93, 140, RiskLevel.YELLOW);

        sim.tick(10L, List.of(patient), prologEngine);
        sim.stabilizePatient(patient);

        for (long tick = 20L; tick <= 30L; tick += 10L) {
            sim.tick(tick, List.of(patient), prologEngine);
            assertEquals(RiskLevel.GREEN, patient.currentRisk());
            sim.stabilizePatient(patient);
        }

        sim.tick(40L, List.of(patient), prologEngine);
        assertEquals(RiskLevel.GREEN, patient.currentRisk());
    }

    @Test
    void stabilizePatientResetsToBaselineAndAppliesCooldown() {
        VitalSignsSimulator sim = new VitalSignsSimulator(2026L, 10);
        PatientInfo patient = activePatient("patient_204", "hypertension", 120, 165, 93, 140, RiskLevel.YELLOW);

        sim.tick(10L, List.of(patient), prologEngine);
        sim.stabilizePatient(patient);

        assertEquals(72, patient.heartRate());
        assertEquals(118, patient.bloodPressure());
        assertEquals(98, patient.spO2());
        assertEquals(92, patient.glucose());
        assertEquals(RiskLevel.GREEN, patient.currentRisk());

        for (long tick = 20L; tick <= 40L; tick += 10L) {
            sim.tick(tick, List.of(patient), prologEngine);
            assertEquals(RiskLevel.GREEN, patient.currentRisk());
        }
    }

    @Test
    void sameSeedProducesDeterministicSequence() {
        VitalSignsSimulator simA = new VitalSignsSimulator(2026L, 10);
        VitalSignsSimulator simB = new VitalSignsSimulator(2026L, 10);

        PatientInfo patA = activePatient("patient_203", "routine_check", 70, 114, 98, 92, RiskLevel.GREEN);
        PatientInfo patB = activePatient("patient_203", "routine_check", 70, 114, 98, 92, RiskLevel.GREEN);

        for (long tick = 10L; tick <= 100L; tick += 10L) {
            simA.tick(tick, List.of(patA), prologEngine);
            simB.tick(tick, List.of(patB), prologEngine);

            assertEquals(patA.heartRate(), patB.heartRate());
            assertEquals(patA.bloodPressure(), patB.bloodPressure());
            assertEquals(patA.spO2(), patB.spO2());
            assertEquals(patA.glucose(), patB.glucose());
            assertEquals(patA.currentRisk(), patB.currentRisk());
        }
    }

    private static PatientInfo activePatient(
            String name,
            String pathology,
            int hr,
            int bp,
            int spo2,
            int glucose,
            RiskLevel initialRisk) {
        PatientInfo p = new PatientInfo(name, pathology, hr, bp, spo2, glucose, new Position(20, 20));
        p.activate();
        p.updateVitals(hr, bp, spo2, glucose, initialRisk);
        return p;
    }
}