package rbac;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import remotecare.rbac.RbacPolicy;
import remotecare.rbac.Role;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Unit tests for the RbacPolicy class, verifying role resolution, action permissions, and data access scopes.
class RbacPolicyTest {

    private RbacPolicy policy;

    @BeforeEach
    void setUp() {
        policy = new RbacPolicy();
    }

    @Test
    void resolvesRolesFromAgentNames() {
        assertEquals(Role.AMBULANCE, policy.resolveRole("ambulance_101"));
        assertEquals(Role.DOCTOR, policy.resolveRole("doctor_501"));
        assertEquals(Role.NURSE, policy.resolveRole("nurse_hub_401"));
        assertEquals(Role.CONTROL_CENTER, policy.resolveRole("control_center"));
        assertEquals(Role.PATIENT, policy.resolveRole("patient_202"));
        assertEquals(Role.UNKNOWN, policy.resolveRole("intruder_999"));
        assertEquals(Role.UNKNOWN, policy.resolveRole(null));
        assertEquals(Role.UNKNOWN, policy.resolveRole("   "));
    }

    @Test
    void allowsAndDeniesActionsByRole() {
        // Ambulance can move and transport patients, but cannot treat or dispatch
        assertTrue(policy.isActionAllowed("ambulance_101", "move_to"));
        assertTrue(policy.isActionAllowed("ambulance_102", "board_patient"));
        assertTrue(policy.isActionAllowed("ambulance_101", "dropoff_patient"));
        assertFalse(policy.isActionAllowed("ambulance_101", "treat_patient"));
        assertFalse(policy.isActionAllowed("ambulance_101", "dispatch_ambulance"));

        // Doctor can manage clinical care, but cannot drive an ambulance
        assertTrue(policy.isActionAllowed("doctor_501", "treat_patient"));
        assertTrue(policy.isActionAllowed("doctor_502", "update_therapy"));
        assertTrue(policy.isActionAllowed("doctor_503", "prescribe_drug"));
        assertTrue(policy.isActionAllowed("doctor_501", "discharge_patient"));
        assertFalse(policy.isActionAllowed("doctor_501", "move_to"));
        assertFalse(policy.isActionAllowed("doctor_501", "board_patient"));

        // Nurse can perform tele-check and triage updates, but not hospital discharge
        // or movement
        assertTrue(policy.isActionAllowed("nurse_hub_401", "telecheck"));
        assertTrue(policy.isActionAllowed("nurse_hub_402", "update_triage_status"));
        assertFalse(policy.isActionAllowed("nurse_hub_401", "move_to"));
        assertFalse(policy.isActionAllowed("nurse_hub_401", "discharge_patient"));

        // Control center coordinates dispatch and CNP, but does not execute physical
        // moves
        assertTrue(policy.isActionAllowed("control_center", "dispatch_ambulance"));
        assertTrue(policy.isActionAllowed("control_center", "assign_nurse"));
        assertTrue(policy.isActionAllowed("control_center", "coordinate_cnp"));
        assertFalse(policy.isActionAllowed("control_center", "move_to"));
        assertFalse(policy.isActionAllowed("control_center", "dropoff_patient"));

        // Patient can only report vitals / trigger emergency
        assertTrue(policy.isActionAllowed("patient_201", "report_vitals"));
        assertTrue(policy.isActionAllowed("patient_202", "trigger_emergency"));
        assertFalse(policy.isActionAllowed("patient_202", "move_to"));
        assertFalse(policy.isActionAllowed("patient_202", "treat_patient"));

        // Unknown agent is denied everything
        assertFalse(policy.isActionAllowed("mystery_agent", "move_to"));
        assertFalse(policy.isActionAllowed("ambulance_101", null));
        assertFalse(policy.isActionAllowed("ambulance_101", " "));
    }

    @Test
    void checksDataAccessScopesByRole() {
        assertTrue(policy.canAccessData("doctor_501", "vitals"));
        assertTrue(policy.canAccessData("doctor_501", "medical_history"));
        assertTrue(policy.canAccessData("doctor_501", "therapy"));
        assertTrue(policy.canAccessData("doctor_501", "drug_interactions"));
        assertFalse(policy.canAccessData("doctor_501", "hospital_capacity"));

        assertTrue(policy.canAccessData("nurse_hub_401", "vitals"));
        assertTrue(policy.canAccessData("nurse_hub_401", "triage_status"));
        assertFalse(policy.canAccessData("nurse_hub_401", "drug_interactions"));

        assertTrue(policy.canAccessData("ambulance_101", "transport_position"));
        assertTrue(policy.canAccessData("ambulance_101", "emergency_code"));
        assertFalse(policy.canAccessData("ambulance_101", "medical_history"));

        assertTrue(policy.canAccessData("control_center", "emergency_code"));
        assertTrue(policy.canAccessData("control_center", "position"));
        assertTrue(policy.canAccessData("control_center", "hospital_capacity"));
        assertFalse(policy.canAccessData("control_center", "therapy"));

        assertTrue(policy.canAccessData("patient_201", "own_vitals"));
        assertTrue(policy.canAccessData("patient_201", "own_therapy"));
        assertFalse(policy.canAccessData("patient_201", "hospital_capacity"));

        assertFalse(policy.canAccessData("mystery_agent", "vitals"));
        assertFalse(policy.canAccessData("doctor_501", null));
    }

    public static void main(final String[] args) {
        final RbacPolicyTest test = new RbacPolicyTest();
        test.setUp();
        test.resolvesRolesFromAgentNames();
        test.allowsAndDeniesActionsByRole();
        test.checksDataAccessScopesByRole();
        System.out.println("All RBAC policy checks passed.");
    }
}