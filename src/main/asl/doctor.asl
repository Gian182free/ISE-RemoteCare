// Doctor agent handling medical assessments and care plans

!start.

+!start : true <-
    .print("Doctor agent online.").

+!treat_emergency(CallId, Patient, Pathology, Hospital)[source(control_center)]
   :  .my_name(Me) & not busy(CallId)
   <- +busy(CallId);
      .print("[DOC] ", Me, " at ", Hospital, " starting care plan for ", Patient,
             " (", Pathology, ") [", CallId, "]");
      derive_care_plan(Patient, Pathology);
      .wait(600);
      discharge_patient(Patient);
      .print("[DOC] ", Me, " completed treatment and discharged ", Patient, " [", CallId, "]");
      -busy(CallId);
      .send(control_center, tell, treatment_completed(CallId, Patient, Hospital)).

+!treat_emergency(CallId, Patient, Pathology, Hospital)[source(control_center)]
   :  .my_name(Me) & busy(CallId)
   <- .print("[DOC] ", Me, " already handling ", CallId, ", skipping duplicate.").