package remotecare.rbac;

import java.util.Locale;

// Enum representing the roles of agents in the RemoteCare simulation,
//  with utility methods for role identification based on agent names.
public enum Role {
    AMBULANCE,
    DOCTOR,
    NURSE,
    CONTROL_CENTER,
    PATIENT,
    HOSPITAL,
    UNKNOWN;

    public static Role fromAgentName(final String agentName) {
        if (agentName == null || agentName.isBlank()) {
            return UNKNOWN;
        }
        final String normalized = agentName.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("control_center") || normalized.startsWith("control_center")) {
            return CONTROL_CENTER;
        }
        if (normalized.startsWith("ambulance")) {
            return AMBULANCE;
        }
        if (normalized.startsWith("doctor")) {
            return DOCTOR;
        }
        if (normalized.startsWith("nurse")) {
            return NURSE;
        }
        if (normalized.startsWith("patient")) {
            return PATIENT;
        }
        if (normalized.startsWith("hospital")) {
            return HOSPITAL;
        }
        return UNKNOWN;
    }
}