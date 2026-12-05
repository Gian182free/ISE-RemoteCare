// Patient agent: dormant until activated, then reports risk level transitions.

+active <- !evaluate_and_report.
+my_condition(_, _) <- !evaluate_and_report.
+at(pos(_, _)) <- !evaluate_and_report.

@patient_report[atomic]
+!evaluate_and_report
    : active & my_condition(Pathology, RiskLevel) & at(pos(X, Y)) & .my_name(Me) &
      not last_reported_risk(RiskLevel)
    <- -+last_reported_risk(RiskLevel);
       .print("[PATIENT] ", Me, " reporting condition: ", Pathology, " [Risk: ", RiskLevel, "] at (", X, ",", Y, ")");
       .send(control_center, achieve, handle_emergency(Me, pos(X, Y), Pathology, RiskLevel)).

+!evaluate_and_report <- true.