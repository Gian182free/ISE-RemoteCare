package model;

import org.junit.jupiter.api.Test;
import remotecare.model.config.LoadConfig;
import remotecare.model.field.GridWorld;
import remotecare.model.patient.PatientInfo;
import remotecare.model.patient.RiskLevel;
import remotecare.model.patient.VitalSignsSimulator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies hospital capacity loading and patient risk reset upon post-care stabilization.
 */
class HospitalCapacityTest {

    @Test
    void loadsPositiveCapacityForAllConfiguredHospitals() {
        final LoadConfig config = LoadConfig.load();
        assertFalse(config.getHospitals().all().isEmpty(), "Expected at least one hospital in config");

        config.getHospitals().all().forEach(hospital ->
                // Adjust getter names if HospitalInfo uses different accessors
                assertTrue(hospital.getMaxCapacity() > 0,
                        "Expected positive capacity for " + hospital.getId()));
    }

    @Test
    void stabilizingDischargedPatientResetsRiskToGreen() {
        final LoadConfig config = LoadConfig.load();
        final GridWorld world = new GridWorld(config);
        final VitalSignsSimulator simulator = new VitalSignsSimulator(2026L, 10);

        final PatientInfo patient = world.getPatientDirectory().find("patient_202").orElseThrow();
        patient.updateVitals(154, 190, 87, 112, RiskLevel.RED);

        simulator.stabilizePatient(patient);

        assertEquals(RiskLevel.GREEN, patient.currentRisk());
    }
}