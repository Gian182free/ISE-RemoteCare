// Control Center: centralized triage router receiving handle_emergency/4 from patients,
// routing yellow cases to nurses, evaluating tele-check reports centrally,
// dispatching ambulances + hospital CNP for red cases, handing off to doctors,
// and coordinating patient return home after treatment completion.

{ include("include/kb_bootstrap.asl") }
{ include("include/cnp_initiator.asl") }

call_counter(0).
cnp_deadline(1500).

!load_medical_kb.

@cc_next_id[atomic]
+!next_call_id(Id)
   :  call_counter(N)
   <- -+call_counter(N + 1);
      Id = N + 1.

// Normalize risk level atoms coming from Java RiskLevel enum or Prolog rules
normalize_risk('GREEN', green).
normalize_risk(green, green).
normalize_risk('YELLOW', yellow).
normalize_risk(yellow, yellow).
normalize_risk('RED', red).
normalize_risk(red, red).

// Incoming Patient Reports (matches patient.asl handle_emergency/4)

+!handle_emergency(Patient, Pos, Pathology, RawRisk)[source(Patient)]
   :  normalize_risk(RawRisk, green)
   <- .print("[CC] Green status for ", Patient, " (", Pathology, ") at ", Pos, "; routine monitoring").

+!handle_emergency(Patient, Pos, Pathology, RawRisk)[source(Patient)]
   :  normalize_risk(RawRisk, yellow) & not case(_, Patient, _, _, _)
   <- !next_call_id(N);
      .concat("call_", N, CallId);
      +case(CallId, Patient, Pos, Pathology, yellow);
      .print("[CC] ", CallId, ": Yellow alert from ", Patient, " (", Pathology, ") at ", Pos);
      !dispatch_nurse(CallId).

+!handle_emergency(Patient, Pos, Pathology, RawRisk)[source(Patient)]
   :  normalize_risk(RawRisk, yellow) & case(ActiveCall, Patient, _, _, _)
   <- .print("[CC] Ignoring duplicate yellow alert from ", Patient, " (active: ", ActiveCall, ")").

+!handle_emergency(Patient, Pos, Pathology, RawRisk)[source(Patient)]
   :  normalize_risk(RawRisk, red) & not case(_, Patient, _, _, _)
   <- !next_call_id(N);
      .concat("call_", N, CallId);
      +case(CallId, Patient, Pos, Pathology, red);
      .print("[CC] ", CallId, ": Red emergency from ", Patient, " (", Pathology, ") at ", Pos);
      !start_red_protocol(CallId).

+!handle_emergency(Patient, Pos, Pathology, RawRisk)[source(Patient)]
   :  normalize_risk(RawRisk, red) & case(ActiveCall, Patient, _, _, _)
   <- .print("[CC] Ignoring duplicate red alert from ", Patient, " (active: ", ActiveCall, ")").

// Yellow Code Management (Territorial Nurses & Central Evaluation)

+!dispatch_nurse(CallId)
   :  case(CallId, Patient, Pos, Pathology, yellow)
   <- !claim_nurse(Nurse);
      +assigned_nurse(CallId, Nurse);
      .print("[CC] ", CallId, ": assigning ", Nurse, " to ", Patient);
      .send(Nurse, achieve, telecheck(CallId, Patient, Pos, Pathology)).

@cc_claim_nurse[atomic]
+!claim_nurse(Nurse)
   :  .df_search("nurse", Nurses)
      & .findall(N, (.member(N, Nurses) & not busy_nurse(N)), [Nurse | _])
   <- +busy_nurse(Nurse).

-!dispatch_nurse(CallId)
   <- .print("[CC] No free nurse for ", CallId, "; retrying...");
      .wait(1500);
      !dispatch_nurse(CallId).

// Central evaluation of the nurse follow-up report: promote to red or close case
+telecheck_report(CallId, Patient, Pos, Pathology, RawRisk)[source(Nurse)]
   :  case(CallId, Patient, _, _, yellow) & normalize_risk(RawRisk, red)
   <- .abolish(telecheck_report(CallId, Patient, Pos, Pathology, RawRisk)[source(Nurse)]);
      -busy_nurse(Nurse);
      .abolish(assigned_nurse(CallId, _));
      -+case(CallId, Patient, Pos, Pathology, red);
      .print("[CC] ", CallId, ": evaluated as RED after tele-check by ", Nurse, " (", Pathology, ")");
      !start_red_protocol(CallId).

+telecheck_report(CallId, Patient, _, Pathology, RawRisk)[source(Nurse)]
   :  case(CallId, Patient, _, _, yellow) & normalize_risk(RawRisk, Normalized) & Normalized \== red
   <- .abolish(telecheck_report(CallId, Patient, _, Pathology, RawRisk)[source(Nurse)]);
      -busy_nurse(Nurse);
      .abolish(assigned_nurse(CallId, _));
      .abolish(case(CallId, _, _, _, _));
      .print("[CC] ", CallId, ": stabilized (", Normalized, ") after tele-check by ", Nurse).

// Red Code Management (Ambulance Dispatch + Hospital CNP)

+!start_red_protocol(CallId)
   :  case(CallId, Patient, Pos, Pathology, red)
   <- !dispatch_ambulance(CallId);
      !cnp_start(CallId, admission(CallId, Patient, Pathology, red, Pos), "hospital").

+!dispatch_ambulance(CallId)
   :  case(CallId, Patient, Pos, _, red)
   <- !claim_ambulance(CallId, Amb);
      -+mission_ref(CallId, Patient, Pos, Amb);
      .print("[CC] ", CallId, ": dispatching ", Amb, " to ", Patient, " at ", Pos);
      .send(Amb, achieve, pickup(CallId, Patient, Pos)).

@cc_claim_nearest[atomic]
+!claim_ambulance(CallId, Amb)
   :  case(CallId, _, pos(X, Y), _, _)
      & .findall(d(Dist, A),
                 (ambulance_pos(A, pos(AX, AY)) & not busy_amb(A)
                  & remotecare.jason.distance(AX, AY, X, Y, Dist)),
                 Candidates)
      & not .empty(Candidates)
   <- .min(Candidates, d(_, Amb));
      +busy_amb(Amb);
      +dispatched(CallId, Amb).

@cc_claim_df[atomic]
+!claim_ambulance(CallId, Amb)
   :  .df_search("ambulance", Ambulances)
      & .findall(A, (.member(A, Ambulances) & not busy_amb(A)), [Amb | _])
   <- +busy_amb(Amb);
      +dispatched(CallId, Amb).

-!dispatch_ambulance(CallId)
   <- .print("[CC] No ambulance available for ", CallId, "; retrying...");
      .wait(1500);
      !dispatch_ambulance(CallId).

// Hospital CNP Callbacks (awarded/no-winner)

+!cnp_awarded(CallId, Hospital, admission(CallId, Patient, _, _, _))
   :  settled(CallId)
   <- .send(Hospital, tell, cancel_admission(CallId, Patient)).

+!cnp_awarded(CallId, Hospital, admission(CallId, Patient, _, _, _))
   :  dispatched(CallId, Amb) & admitted_to(CallId, Previous) & Previous \== Hospital
   <- .print("[CC] ", CallId, ": rerouting from ", Previous, " to ", Hospital);
      .send(Previous, tell, cancel_admission(CallId, Patient));
      -+admitted_to(CallId, Hospital);
      .send(Amb, tell, transport_to(CallId, Hospital)).

+!cnp_awarded(CallId, Hospital, _)
   :  dispatched(CallId, Amb)
   <- -+admitted_to(CallId, Hospital);
      if (hospital_pos(Hospital, pos(HX, HY))) {
         .send(Amb, tell, hospital_pos(Hospital, pos(HX, HY)));
      };
      .send(Amb, tell, transport_to(CallId, Hospital)).

+!cnp_no_winner(CallId, _)
   :  settled(CallId)
   <- true.

+!cnp_no_winner(CallId, admission(CallId, Patient, Pathology, Code, Pos))
   <- .print("[CNP] No hospital replied for ", CallId, "; retrying");
      .abolish(excluded(CallId, _));
      .wait(1000);
      !cnp_start(CallId, admission(CallId, Patient, Pathology, Code, Pos), "hospital").

// Ambulance Callbacks & Handoff to Doctors

+delivered(CallId, Hospital)[source(Amb)]
   :  case(CallId, Patient, _, Pathology, _)
   <- .abolish(delivered(CallId, Hospital)[source(Amb)]);
      +settled(CallId);
      -dispatched(CallId, Amb);
      -+admitted_to(CallId, Hospital);
      if (not mission_ref(CallId, Patient, _, Amb)) {
         -busy_amb(Amb);
      };
      .print("[CC] ", CallId, ": ", Patient, " delivered to ", Hospital, " by ", Amb);
      !handoff_to_doctors(CallId, Patient, Pathology, Hospital);
      .abolish(excluded(CallId, _));
      .abolish(case(CallId, _, _, _, _));
      .abolish(admitted_to(CallId, _)).

// Hand off red-code patient to a single available doctor assigned to the hospital
+!handoff_to_doctors(CallId, Patient, Pathology, Hospital)
   :  .findall(D, hospital_doctor(Hospital, D), [PrimaryDoctor | _])
      & not busy_doctor(PrimaryDoctor)
   <- +busy_doctor(PrimaryDoctor);
      +treating_patient(PrimaryDoctor, CallId, Patient, Hospital);
      .print("[CC] ", CallId, ": assigning primary doctor ", PrimaryDoctor,
             " at ", Hospital, " for ", Patient);
      .send(PrimaryDoctor, achieve, treat_emergency(CallId, Patient, Pathology, Hospital)).

// Fallback if all hospital doctors are currently marked busy
+!handoff_to_doctors(CallId, Patient, Pathology, Hospital)
   :  .findall(D, hospital_doctor(Hospital, D), [FallbackDoctor | _])
   <- +treating_patient(FallbackDoctor, CallId, Patient, Hospital);
      .print("[CC] ", CallId, ": all doctors busy at ", Hospital,
             "; assigning ", FallbackDoctor, " for ", Patient);
      .send(FallbackDoctor, achieve, treat_emergency(CallId, Patient, Pathology, Hospital)).

// Last-resort fallback via DF if no hospital_doctor/2 belief was registered
+!handoff_to_doctors(CallId, Patient, Pathology, Hospital)
   :  .df_search("doctor", [Doc | _])
   <- +treating_patient(Doc, CallId, Patient, Hospital);
      .send(Doc, achieve, treat_emergency(CallId, Patient, Pathology, Hospital)).

// Post-treatment discharge: release bed, free doctor, and return patient home once
+treatment_completed(CallId, Patient, Hospital)[source(_)]
   :  not home_return_dispatched(CallId)
      & mission_ref(CallId, Patient, Pos, Amb)
   <- +home_return_dispatched(CallId);
      +returning_patient(Amb, Patient, CallId);
      if (treating_patient(Doc, CallId, Patient, _)) {
         -busy_doctor(Doc);
         -treating_patient(Doc, CallId, Patient, _);
      };
      .send(Hospital, tell, patient_discharged(CallId));
      if (hospital_pos(Hospital, HPos)) {
         .print("[CC] ", CallId, ": treatment completed at ", Hospital, "; sending ", Amb, " to return ", Patient, " home to ", Pos);
         .send(Amb, achieve, return_patient_home(Patient, Pos, HPos));
      } else {
         .print("[CC] ", CallId, ": treatment completed at ", Hospital, "; sending ", Amb, " to return ", Patient, " home to ", Pos);
         .send(Amb, achieve, return_patient_home(Patient, Pos, pos(15, 15)));
      }.

+pickup_failed(CallId)[source(Amb)]
   :  dispatched(CallId, Amb)
   <- .abolish(pickup_failed(CallId)[source(Amb)]);
      -busy_amb(Amb);
      -dispatched(CallId, Amb);
      .print("[CC] ", CallId, ": pickup failed for ", Amb, "; redispatching");
      .wait(500);
      !dispatch_ambulance(CallId).

+transport_failed(CallId, Hospital)[source(Amb)]
   :  admitted_to(CallId, Hospital) & case(CallId, Patient, Pos, Pathology, _)
   <- .abolish(transport_failed(CallId, Hospital)[source(Amb)]);
      +excluded(CallId, Hospital);
      .print("[CC] ", CallId, ": delivery failed at ", Hospital, "; reopening CNP");
      !cnp_start(CallId, admission(CallId, Patient, Pathology, red, Pos), "hospital").

// Cleanup completed call beliefs once return-home has been dispatched
+treatment_completed(CallId, Patient, _)[source(_)]
   :  home_return_dispatched(CallId)
   <- -settled(CallId);
      -home_return_dispatched(CallId);
      .abolish(mission_ref(CallId, Patient, _, _)).

+returned_home(Patient, Pos)[source(Amb)]
   <- .abolish(returned_home(Patient, Pos)[source(Amb)]);
      .abolish(returning_patient(Amb, Patient, _));
      -busy_amb(Amb);
      .print("[CC] ", Patient, " back home at ", Pos).

+returned_home(Patient, Pos)[source(_)]
   <- .abolish(returned_home(Patient, Pos)[source(_)]);
      .abolish(returning_patient(_, Patient, _));
      .print("[CC] ", Patient, " back home at ", Pos).

priority_code(red, 3).
priority_code(yellow, 2).
priority_code(green, 1).

// Enqueue yellow and red alerts while preventing duplicate cases for the same patient
+!handle_emergency(Patient, Pos, Pathology, RawRisk)[source(Patient)]
   :  normalize_risk(RawRisk, NormRisk) & NormRisk \== green
      & not case(_, Patient, _, _, _)
      & not queued_call(_, _, _, Patient, _, _, _)
   <- !next_call_id(N);
      .concat("call_", N, CallId);
      priority_code(NormRisk, Prio);
      +queued_call(N, Prio, CallId, Patient, Pos, Pathology, NormRisk);
      .print("[CC] Queued ", CallId, " (", NormRisk, ", prio=", Prio, ") for ", Patient);
      !process_priority_queue.

// Ignore duplicate yellow/red alerts if an active or queued case already exists
+!handle_emergency(Patient, _, _, RawRisk)[source(Patient)]
   :  normalize_risk(RawRisk, NormRisk) & NormRisk \== green
      & (case(ActiveCall, Patient, _, _, _) | queued_call(_, _, ActiveCall, Patient, _, _, _))
   <- .print("[CC] Ignoring duplicate ", NormRisk, " alert from ", Patient, " (active/queued: ", ActiveCall, ")").

// Always dequeue the highest-priority alert first (RED > YELLOW), using FIFO order (lowest Seq) as tie-breaker
@cc_process_queue[atomic]
+!process_priority_queue
   :  .findall(q(Prio, Seq, CallId),
                queued_call(Seq, Prio, CallId, _, _, _, _),
                Queue)
      & not .empty(Queue)
   <- !pick_best_queued(Queue, q(_, _, BestCallId));
      -queued_call(Seq, Prio, BestCallId, Patient, Pos, Pathology, Risk);
      +case(BestCallId, Patient, Pos, Pathology, Risk);
      .print("[CC] Dequeued ", BestCallId, " (", Risk, ", prio=", Prio, ") for ", Patient);
      if (Risk == red) {
         !start_red_protocol(BestCallId);
      } else {
         !dispatch_nurse(BestCallId);
      }.

+!process_priority_queue.

// Select the queued item with highest priority (Prio) and earliest sequence number (Seq)
+!pick_best_queued([Single], Single).

+!pick_best_queued([q(P1, S1, C1) | Tail], Best)
   <- !pick_best_queued(Tail, q(P2, S2, C2));
      if (P1 > P2 | (P1 == P2 & S1 < S2)) {
         Best = q(P1, S1, C1);
      } else {
         Best = q(P2, S2, C2);
      }.