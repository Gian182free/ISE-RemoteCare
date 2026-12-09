// Hospital agent logic for handling patient admissions
// using a CNP (Contract Net Protocol) approach.

active_patients(0).
configured_capacity(3).
bid_load_weight(5).

!init_hospital.

// Register hospital on DF and cache position once percepts are available
+!init_hospital
   :  .my_name(Me) & at(pos(X, Y))
   <- +my_pos(X, Y);
      .df_register("hospital");
      .print("[HOSP] ", Me, " registered as hospital at pos(", X, ",", Y, ")").

+!init_hospital
   <- .wait(200);
      !init_hospital.

// Keep cached position updated if environment percepts change
+at(pos(X, Y))
   <- -+my_pos(X, Y).

// Store configured bed capacity in a local belief to avoid percept conflicts
+max_capacity(Max)
   :  Max > 0
   <- -+configured_capacity(Max);
      .print("[HOSP] ", Max, " max capacity configured").

// Respond to CNP call for proposal when capacity is available
+cfp(CnpId, admission(CallId, Patient, Pathology, Code, pos(PX, PY)))[source(CC)]
   :  my_pos(HX, HY) & active_patients(Count) & configured_capacity(Max) & Count < Max
      & bid_load_weight(Weight)
      & remotecare.jason.distance(HX, HY, PX, PY, Dist)
   <- Cost = Dist + (Count * Weight);
      .print("[HOSP] ", CallId, " CNP ", CnpId, ": proposing cost ", Cost,
             " (dist=", Dist, ", active=", Count, "/", Max, ") to ", CC);
      .send(CC, tell, propose(CnpId, Cost)).

// Skip bidding when hospital is at full capacity
+cfp(CnpId, admission(CallId, _, _, _, _))[source(CC)]
   :  active_patients(Count) & configured_capacity(Max) & Count >= Max
   <- .print("[HOSP] ", CallId, " CNP ", CnpId, ": full (", Count, "/", Max, "), no bid").

// Accept or refuse proposals based on current capacity
+accept_proposal(CnpId, admission(CallId, Patient, Pathology, Code, Pos))[source(CC)]
   :  active_patients(Count) & configured_capacity(Max) & Count < Max
   <- -+active_patients(Count + 1);
      +admitted_patient(CallId, Patient, Pathology, Code, Pos);
      .print("[HOSP] ", CallId, ": accepted admission for ", Patient,
             " (active=", Count + 1, "/", Max, ")");
      .send(CC, tell, admission_confirmed(CnpId, CallId)).

// Refuse proposals if the hospital is at full capacity
+accept_proposal(CnpId, admission(CallId, Patient, _, _, _))[source(CC)]
   :  active_patients(Count) & configured_capacity(Max) & Count >= Max
   <- .print("[HOSP] ", CallId, ": capacity full (", Count, "/", Max, "), refusing admission");
      .send(CC, tell, admission_full(CnpId, CallId)).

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