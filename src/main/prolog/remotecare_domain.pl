% Clinical Intervention Plan Generation for RemoteCare

action(check_vitals(Patient),
        [pending_check(Patient), sensor_active(Patient)],
        [vitals_checked(Patient)],
        [pending_check(Patient)]).

action(acquire(Equipment),
        [available(Equipment), needed(Equipment), \+ used(Equipment)],
        [held(Equipment)],
        [available(Equipment)]).

action(release(Equipment),
        [held(Equipment), treated_flag],
        [available(Equipment), nothing_held, used(Equipment)],
        [held(Equipment)]).

action(treat_patient(Patient, red),
        [vitals_checked(Patient), held(icu_bed), risk_code(red)],
        [treated(Patient), treated_flag],
        []).

action(treat_patient(Patient, yellow),
        [vitals_checked(Patient), held(teleconsult), risk_code(yellow)],
        [treated(Patient), treated_flag],
        []).

action(treat_patient(Patient, green),
        [vitals_checked(Patient), risk_code(green)],
        [treated(Patient), nothing_held, treated_flag],
        []).

action(discharge(Patient),
        [treated(Patient), nothing_held],
        [discharged(Patient)],
        []).

% Generation of the clinical intervention plan

care_plan(Patient, _Pathology, Code, Plan) :-
    initial_state(Patient, Code, State),
    plan(State, [discharged(Patient)], Plan).

initial_state(Patient, Code, State) :-
    treatment_extras(Code, Extras),
    append([pending_check(Patient), sensor_active(Patient), risk_code(Code)], Extras, State).

treatment_extras(red, [available(icu_bed), needed(icu_bed)]).
treatment_extras(yellow, [available(teleconsult), needed(teleconsult)]).
treatment_extras(green, [nothing_held]).

% Clinical Thresholds (Single Source of Truth)

% Thresholds for RED level
threshold(spo2, red, max_exclusive, 90).
threshold(bp, red, high_inclusive, 180).
threshold(bp, red, low_inclusive, 80).
threshold(hr, red, high_inclusive, 140).
threshold(hr, red, low_inclusive, 45).
threshold(glucose, red, high_inclusive, 300).
threshold(glucose, red, low_inclusive, 50).

% Thresholds for YELLOW level
threshold(spo2, yellow, max_inclusive, 94).
threshold(bp, yellow, high_inclusive, 140).
threshold(bp, yellow, low_inclusive, 90).
threshold(hr, yellow, high_inclusive, 100).
threshold(hr, yellow, low_inclusive, 55).
threshold(glucose, yellow, high_inclusive, 200).
threshold(glucose, yellow, low_inclusive, 70).

% Warning pathology mild-deviation thresholds
warning_threshold(bp_high, 132).
warning_threshold(hr_high, 92).
warning_threshold(glucose_low, 75).
warning_threshold(glucose_high, 160).

% Pathologies with explicit severity weight
critical_pathology(cardiac_arrest).
critical_pathology(stroke).
critical_pathology(respiratory_failure).

warning_pathology(hypertension).
warning_pathology(arrhythmia).
warning_pathology(hypoglycemia).
warning_pathology(hyperglycemia).

% Dynamic Risk Evaluation Rules (vital signs + pathology severity)

abnormal_vital(HR, BP, SpO2, Glucose) :-
    ( threshold(spo2, yellow, max_inclusive, SpO2Warn), SpO2 =< SpO2Warn
    ; threshold(bp, yellow, high_inclusive, BPHighW), BP >= BPHighW
    ; threshold(bp, yellow, low_inclusive, BPLowW), BP < BPLowW
    ; threshold(hr, yellow, high_inclusive, HRHighW), HR >= HRHighW
    ; threshold(hr, yellow, low_inclusive, HRLowW), HR < HRLowW
    ; threshold(glucose, yellow, high_inclusive, GluHighW), Glucose >= GluHighW
    ; threshold(glucose, yellow, low_inclusive, GluLowW), Glucose < GluLowW
    ).

critical_vital(HR, BP, SpO2, Glucose) :-
    ( threshold(spo2, red, max_exclusive, SpO2Max), SpO2 < SpO2Max
    ; threshold(bp, red, high_inclusive, BPHigh), BP >= BPHigh
    ; threshold(bp, red, low_inclusive, BPLow), BP < BPLow
    ; threshold(hr, red, high_inclusive, HRHigh), HR >= HRHigh
    ; threshold(hr, red, low_inclusive, HRLow), HR < HRLow
    ; threshold(glucose, red, high_inclusive, GluHigh), Glucose >= GluHigh
    ; threshold(glucose, red, low_inclusive, GluLow), Glucose < GluLow
    ).

warning_condition(HR, BP, Glucose) :-
    ( warning_threshold(bp_high, BPHighWarn), BP >= BPHighWarn
    ; warning_threshold(hr_high, HRHighWarn), HR >= HRHighWarn
    ; warning_threshold(glucose_low, GluLowWarn), Glucose < GluLowWarn
    ; warning_threshold(glucose_high, GluHighWarn), Glucose > GluHighWarn
    ).

evaluate_risk(Pathology, HR, BP, SpO2, Glucose, red) :-
    ( critical_vital(HR, BP, SpO2, Glucose)
    ; critical_pathology(Pathology), abnormal_vital(HR, BP, SpO2, Glucose)
    ),
    !.

evaluate_risk(Pathology, HR, BP, SpO2, Glucose, yellow) :-
    ( abnormal_vital(HR, BP, SpO2, Glucose)
    ; warning_pathology(Pathology), warning_condition(HR, BP, Glucose)
    ),
    !.

evaluate_risk(_, _, _, _, _, green).

% Simulation event triggers and physical sensor clamping bounds

red_trigger(hr, 140).
red_trigger(bp, 185).
red_trigger(spo2_max, 87).

yellow_trigger(hr, 100).
yellow_trigger(bp, 145).
yellow_trigger(glucose_max, 68).

vital_bounds(hr, 55, 180).
vital_bounds(bp, 90, 210).
vital_bounds(spo2, 85, 100).
vital_bounds(glucose, 55, 250).

exceeds_threshold(Value, Target) :-
    Value >= Target.

below_threshold(Value, Target) :-
    Value =< Target.