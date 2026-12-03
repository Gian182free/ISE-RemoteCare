package prolog;

import alice.tuprolog.Prolog;
import alice.tuprolog.SolveInfo;
import alice.tuprolog.Struct;
import alice.tuprolog.Term;
import alice.tuprolog.Theory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StripsTest {

    private Prolog engine;

    @BeforeEach
    void setUp() throws Exception {
        engine = new Prolog();
        engine.addTheory(new Theory(new FileInputStream("src/main/prolog/strips.pl")));
        engine.addTheory(new Theory(new FileInputStream("src/main/prolog/remotecare_domain.pl")));
    }

    @Test
    void derivesPlanForRedCode() throws Exception {
        final List<String> steps = solvePlan("patient_202", "cardiac_arrest", "red");
        assertEquals(
                List.of(
                        "check_vitals(patient_202)",
                        "acquire(icu_bed)",
                        "treat_patient(patient_202,red)",
                        "release(icu_bed)",
                        "discharge(patient_202)"
                ),
                steps
        );
    }

    @Test
    void derivesPlanForYellowCode() throws Exception {
        final List<String> steps = solvePlan("patient_204", "hypertension", "yellow");
        assertEquals(
                List.of(
                        "check_vitals(patient_204)",
                        "acquire(teleconsult)",
                        "treat_patient(patient_204,yellow)",
                        "release(teleconsult)",
                        "discharge(patient_204)"
                ),
                steps
        );
    }

    @Test
    void derivesPlanForGreenCode() throws Exception {
        final List<String> steps = solvePlan("patient_201", "routine_check", "green");
        assertEquals(
                List.of(
                        "check_vitals(patient_201)",
                        "treat_patient(patient_201,green)",
                        "discharge(patient_201)"
                ),
                steps
        );
    }

    private List<String> solvePlan(final String patient, final String pathology, final String code)
            throws Exception {
        final String query = "care_plan(" + patient + ", " + pathology + ", " + code + ", Plan).";
        final SolveInfo info = engine.solve(query);
        assertTrue(info.isSuccess(), "Expected care_plan/4 to succeed for query: " + query);

        final Term planTerm = info.getTerm("Plan");
        assertTrue(planTerm instanceof Struct listStruct && listStruct.isList(),
                "Expected Plan to be a Prolog list, got: " + planTerm);

        final List<String> result = new ArrayList<>();
        final var iterator = ((Struct) planTerm).listIterator();
        while (iterator.hasNext()) {
            result.add(iterator.next().toString().replaceAll("\\s+", ""));
        }
        return result;
    }
}