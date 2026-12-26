package remotecare.model.patient;

import java.util.Locale;

/**
 * Clinical risk tiers used for patient triage and emergency routing.
 */
public enum RiskLevel {

    GREEN,
    YELLOW,
    RED;

    /** Lowercase atom used in percepts and Prolog facts: {@code green}, {@code yellow} or {@code red}. */
    public String atom() {
        return name().toLowerCase(Locale.ROOT);
    }
}
