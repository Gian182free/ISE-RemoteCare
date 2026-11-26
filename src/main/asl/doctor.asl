// Doctor agent handling medical assessments and care plans

!start.

+!start : true <-
    .print("Doctor agent online.").

+!treat_emergency(CallId, Patient, Pathology, Hospital)[source(control_center)]
   :  .my_name(Me) & not busy(CallId)
   <- +busy(CallId);
      .print("[DOC] ", Me, " at ", Hospital, " starting care plan for ", Patient,
             " (", Pathology, ") [", CallId, "]");
      // Qui puoi agganciare la query a tuProlog / care plan se disponibile
      .wait(600);
      .print("[DOC] ", Me, " completed treatment for ", Patient, " [", CallId, "]");
      -busy(CallId);
      .send(control_center, tell, treatment_completed(CallId, Patient, Hospital)).

+!treat_emergency(CallId, Patient, Pathology, Hospital)[source(control_center)]
   :  .my_name(Me) & busy(CallId)
   <- .print("[DOC] ", Me, " already handling ", CallId, ", skipping duplicate.").