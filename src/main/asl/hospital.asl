// Hospital agent: advertises on the DF, computes load-aware bids via CNP,
// tracks active patients, and coordinates clinical admission handoffs.

active_patients(0).
bid_load_weight(5).

!init_hospital.

+!init_hospital
   :  .my_name(Me) & at(pos(X, Y))
   <- +my_pos(X, Y);
      .df_register("hospital");
      .print("[HOSP] ", Me, " registered as hospital at pos(", X, ",", Y, ")").

+!init_hospital
   <- .wait(200);
      !init_hospital.

// Keep position updated if percepts arrive later
+at(pos(X, Y))
   <- -+my_pos(X, Y).

// Respond to Contract Net Call for Proposal with Java Position Manhattan distance + load penalty
+cfp(CnpId, admission(CallId, Patient, Pathology, Code, pos(PX, PY)))[source(CC)]
   :  my_pos(HX, HY) & active_patients(Count) & bid_load_weight(Weight)
      & remotecare.jason.distance(HX, HY, PX, PY, Dist)
   <- Cost = Dist + (Count * Weight);
      .print("[HOSP] ", CallId, " CNP ", CnpId, ": proposing cost ", Cost,
             " (dist=", Dist, ", active=", Count, ") to ", CC);
      .send(CC, tell, propose(CnpId, Cost)).

+accept_proposal(CnpId, admission(CallId, Patient, Pathology, Code, Pos))[source(CC)]
   :  active_patients(Count)
   <- -+active_patients(Count + 1);
      +admitted_patient(CallId, Patient, Pathology, Code, Pos);
      .print("[HOSP] ", CallId, ": accepted admission for ", Patient,
             " (active=", Count + 1, ")");
      .send(CC, tell, admission_confirmed(CnpId, CallId)).

+reject_proposal(CnpId)[source(_)]
   <- .abolish(reject_proposal(CnpId)).

+cancel_admission(CallId, Patient)[source(CC)]
   :  admitted_patient(CallId, Patient, _, _, _) & active_patients(Count) & Count > 0
   <- -admitted_patient(CallId, Patient, _, _, _);
      -+active_patients(Count - 1);
      .print("[HOSP] ", CallId, ": cancelled admission for ", Patient,
             " (active=", Count - 1, ")").

+patient_discharged(CallId)[source(_)]
   :  admitted_patient(CallId, Patient, _, _, _) & active_patients(Count) & Count > 0
   <- -admitted_patient(CallId, Patient, _, _, _);
      -+active_patients(Count - 1);
      .print("[HOSP] ", CallId, ": discharged ", Patient,
             " (active=", Count - 1, ")").