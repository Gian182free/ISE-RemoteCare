package remotecare.env;

import jason.asSyntax.ASSyntax;
import jason.asSyntax.Literal;
import jason.asSyntax.parser.ParseException;
import remotecare.model.config.LoadConfig;
import remotecare.model.doctor.DoctorInfo;
import remotecare.model.field.GridWorld;
import remotecare.model.general.Position;
import remotecare.model.hospital.HospitalInfo;
import remotecare.model.nurse.NurseInfo;
import remotecare.model.patient.PatientInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// Helper class to map the current state of the simulation environment into percepts for each agent.
final class AgentPerceptionMapper {

    private final LoadConfig config;
    private final GridWorld gridWorld;

    AgentPerceptionMapper(final LoadConfig config, final GridWorld gridWorld) {
        this.config = config;
        this.gridWorld = gridWorld;
    }

    List<Literal> perceptsFor(final String agentName) {
        if (config == null || gridWorld == null || agentName == null) {
            return List.of();
        }

        final List<Literal> percepts = new ArrayList<>();

        if ("control_center".equals(agentName)) {
            controlCenterPercepts(percepts);
            return percepts;
        }

        final var ambOpt = gridWorld.getAmbulance(agentName);
        if (ambOpt.isPresent()) {
            final Position p = ambOpt.get().getPosition();
            percepts.add(lit("at(pos(%d, %d))", p.x(), p.y()));
            return percepts;
        }

        for (final HospitalInfo hosp : config.getHospitals().all()) {
            if (hosp.getId().equals(agentName)) {
                final Position p = hosp.getPosition();
                percepts.add(lit("at(pos(%d, %d))", p.x(), p.y()));
                percepts.add(lit("max_capacity(%d)", hosp.getMaxCapacity()));
                return percepts;
            }
        }

        for (final NurseInfo nurse : config.getNurses().all()) {
            if (nurse.getId().equals(agentName)) {
                percepts.add(lit("assigned_hospital(%s)", nurse.getHospitalId()));
                return percepts;
            }
        }

        for (final DoctorInfo doc : config.getDoctors().all()) {
            if (doc.getId().equals(agentName)) {
                percepts.add(lit("assigned_hospital(%s)", doc.getHospitalId()));
                return percepts;
            }
        }

        for (final PatientInfo pat : gridWorld.getPatientDirectory().all()) {
            if (pat.name().equals(agentName)) {
                final Position p = pat.position();
                final String riskAtom = pat.currentRisk() != null
                        ? normalizeUrgency(pat.currentRisk().name())
                        : "green";
                final String pathology = (pat.pathology() != null && !pat.pathology().isBlank())
                        ? pat.pathology()
                        : defaultPathology(riskAtom);
                percepts.add(lit("active"));
                percepts.add(lit("at(pos(%d, %d))", p.x(), p.y()));
                percepts.add(lit("my_condition(%s, %s)", pathology, riskAtom));
                return percepts;
            }
        }

        return percepts;
    }

    private void controlCenterPercepts(final List<Literal> out) {
        for (final var amb : gridWorld.getAllAmbulances()) {
            final Position p = amb.getPosition();
            out.add(lit("ambulance_pos(%s, pos(%d, %d))", amb.getId(), p.x(), p.y()));
        }
        for (final HospitalInfo hosp : config.getHospitals().all()) {
            final Position p = hosp.getPosition();
            out.add(lit("hospital_pos(%s, pos(%d, %d))", hosp.getId(), p.x(), p.y()));
            out.add(lit("hospital_capacity(%s, %d, %d)",
                    hosp.getId(), hosp.getActiveAdmissions(), hosp.getMaxCapacity()));
        }
        for (final DoctorInfo doc : config.getDoctors().all()) {
            out.add(lit("hospital_doctor(%s, %s)", doc.getHospitalId(), doc.getId()));
        }
    }

    private static String normalizeUrgency(final String urgency) {
        if (urgency == null || urgency.isBlank()) {
            return "green";
        }
        return switch (urgency.trim().toUpperCase(Locale.ROOT)) {
            case "RED", "CRITICAL", "HIGH" -> "red";
            case "YELLOW", "MEDIUM", "MODERATE" -> "yellow";
            default -> "green";
        };
    }

    private static String defaultPathology(final String riskAtom) {
        return switch (riskAtom) {
            case "red" -> "cardiac_arrest";
            case "yellow" -> "hypertension";
            default -> "routine_check";
        };
    }

    private static Literal lit(final String format, final Object... args) {
        final String raw = String.format(Locale.ROOT, format, args);
        try {
            return ASSyntax.parseLiteral(raw);
        } catch (final ParseException e) {
            throw new IllegalStateException("Invalid percept literal: " + raw, e);
        }
    }
}