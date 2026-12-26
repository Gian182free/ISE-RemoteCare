package remotecare.env;

import jason.asSyntax.ASSyntax;
import jason.asSyntax.Literal;
import jason.asSyntax.parser.ParseException;
import remotecare.model.config.LoadConfig;
import remotecare.model.doctor.DoctorInfo;
import remotecare.model.field.GridWorld;
import remotecare.model.general.Position;
import remotecare.model.hospital.HospitalInfo;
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
        if (agentName == null) {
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

        for (final PatientInfo pat : gridWorld.getPatientDirectory().all()) {
            if (pat.name().equals(agentName)) {
                final Position p = pat.position();
                final String riskAtom = pat.currentRisk() != null
                        ? pat.currentRisk().atom()
                        : "green";
                final String pathology = PrologClinicalEngine.normalizeAtom(pat.pathology(), "unknown");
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
        }
        for (final DoctorInfo doc : config.getDoctors().all()) {
            out.add(lit("hospital_doctor(%s, %s)", doc.getHospitalId(), doc.getId()));
        }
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