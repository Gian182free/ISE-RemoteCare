// Nurse agent: registers on the DF and performs remote tele-check on yellow
// alerts, returning the follow-up status to the control center for evaluation.

!init_nurse.

+!init_nurse
   :  .my_name(Me)
   <- .df_register("nurse");
      .print("[NURSE] ", Me, " registered for yellow-code tele-assistance").

+!telecheck(CallId, Patient, Pos, Pathology)[source(control_center)]
   :  .my_name(Me)
   <- +handling_yellow(CallId, Patient, Pos, Pathology);
      .print("[NURSE] ", Me, " running tele-check on ", Patient, " (", Pathology, ") at ", Pos, " [", CallId, "]");
      .wait(1500);
      !send_telecheck_report(CallId, Patient, Pos, Pathology).

// Stabilize the patient and report the follow-up status back to the control center
+!send_telecheck_report(CallId, Patient, Pos, Pathology)
   :  .my_name(Me)
   <- -handling_yellow(CallId, Patient, Pos, Pathology);
      stabilize_patient(Patient);
      .print("[NURSE] ", Me, " reporting stable follow-up for ", CallId, " (", Patient, ") to control_center");
      .send(control_center, tell, telecheck_report(CallId, Patient, Pos, Pathology, green)).