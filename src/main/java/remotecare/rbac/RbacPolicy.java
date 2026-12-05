package remotecare.rbac;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// RBAC (Role-Based Access Control) policy class that defines allowed actions and
// data scopes for each role in the RemoteCare simulation.
public final class RbacPolicy {

    private static final Map<Role, Set<String>> ALLOWED_ACTIONS = new EnumMap<>(Role.class);
    private static final Map<Role, Set<String>> ALLOWED_DATA_SCOPES = new EnumMap<>(Role.class);

    static {
        ALLOWED_ACTIONS.put(Role.AMBULANCE, Set.of(
                "move_to",
                "board_patient",
                "dropoff_patient"));
        ALLOWED_ACTIONS.put(Role.DOCTOR, Set.of(
                "derive_care_plan",
                "treat_patient",
                "update_therapy",
                "prescribe_drug",
                "discharge_patient"));
        ALLOWED_ACTIONS.put(Role.NURSE, Set.of(
                "telecheck",
                "update_triage_status"));
        ALLOWED_ACTIONS.put(Role.CONTROL_CENTER, Set.of(
                "dispatch_ambulance",
                "assign_nurse",
                "coordinate_cnp"));
        ALLOWED_ACTIONS.put(Role.PATIENT, Set.of(
                "report_vitals",
                "trigger_emergency"));
        ALLOWED_ACTIONS.put(Role.HOSPITAL, Set.of(
                "admit_patient",
                "discharge_patient"));
        ALLOWED_ACTIONS.put(Role.UNKNOWN, Set.of());
        ALLOWED_ACTIONS.put(Role.NURSE, Set.of(
                "telecheck",
                "update_triage_status",
                "stabilize_patient"));

        ALLOWED_DATA_SCOPES.put(Role.AMBULANCE, Set.of("transport_position", "emergency_code"));
        ALLOWED_DATA_SCOPES.put(Role.DOCTOR, Set.of("vitals", "medical_history", "therapy", "drug_interactions"));
        ALLOWED_DATA_SCOPES.put(Role.NURSE, Set.of("vitals", "triage_status"));
        ALLOWED_DATA_SCOPES.put(Role.CONTROL_CENTER, Set.of("emergency_code", "position", "hospital_capacity"));
        ALLOWED_DATA_SCOPES.put(Role.PATIENT, Set.of("own_vitals", "own_therapy"));
        ALLOWED_DATA_SCOPES.put(Role.HOSPITAL, Set.of("hospital_capacity", "emergency_code", "vitals"));
        ALLOWED_DATA_SCOPES.put(Role.UNKNOWN, Set.of());
    }

    public Role resolveRole(final String agentName) {
        return Role.fromAgentName(agentName);
    }

    public boolean isActionAllowed(final String agentName, final String actionFunctor) {
        final Role role = resolveRole(agentName);
        if (actionFunctor == null || actionFunctor.isBlank()) {
            return false;
        }
        final String action = actionFunctor.trim().toLowerCase(Locale.ROOT);
        return ALLOWED_ACTIONS.getOrDefault(role, Set.of()).contains(action);
    }

    public boolean canAccessData(final String agentName, final String dataScope) {
        final Role role = resolveRole(agentName);
        if (dataScope == null || dataScope.isBlank()) {
            return false;
        }
        final String scope = dataScope.trim().toLowerCase(Locale.ROOT);
        return ALLOWED_DATA_SCOPES.getOrDefault(role, Set.of()).contains(scope);
    }
}