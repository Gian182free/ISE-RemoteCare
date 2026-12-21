// Control Center: centralized triage router with priority queue,
// yellow tele-check routing, red ambulance + hospital CNP dispatch,
// doctor handoff, and sequential home-return drain after red emergencies.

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

priority_code(red, 3).
priority_code(yellow, 2).
priority_code(green, 1).

// True when any red emergency is currently queued or active
has_pending_red :-
   queued_call(_, _, _, _, _, _, red)
   | case(_, _, _, _, red).

// True when an active red call still needs an ambulance dispatched
has_unassigned_red :-
   case(CallId, _, _, _, red)
   & not settled(CallId)
   & not dispatched(CallId, _)
   & not direct_hospital_case(CallId).

// Record home position whenever a patient reports a condition
+!record_home_pos(Patient, Pos)
   :  not home_addr(Patient, _)
   <- +home_addr(Patient, Pos).

+!record_home_pos(_, _).

// Incoming Patient Reports
+!handle_emergency(Patient, Pos, Pathology, RawRisk)[source(Patient)]
   :  normalize_risk(RawRisk, green)
   <- !record_home_pos(Patient, Pos);
      .print("[CC] Green status for ", Patient, " (", Pathology, ") at ", Pos, "; routine monitoring").

// Enqueue yellow and red alerts while preventing duplicate cases for the same patient
+!handle_emergency(Patient, Pos, Pathology, RawRisk)[source(Patient)]
   :  normalize_risk(RawRisk, NormRisk) & NormRisk \== green
      & priority_code(NormRisk, Prio)
      & not case(_, Patient, _, _, _)
      & not queued_call(_, _, _, Patient, _, _, _)
   <- !record_home_pos(Patient, Pos);
      !next_call_id(N);
      .concat("call_", N, CallId);
      +call_seq(CallId, N);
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
      !dequeue_call(BestCallId).

+!process_priority_queue
   <- !drain_home_returns.

+!dequeue_call(CallId)
   :  queued_call(Seq, Prio, CallId, Patient, Pos, Pathology, red)
   <- -queued_call(Seq, Prio, CallId, Patient, Pos, Pathology, red);
      +case(CallId, Patient, Pos, Pathology, red);
      .print("[CC] Dequeued ", CallId, " (red, prio=", Prio, ") for ", Patient);
      !start_red_protocol(CallId).

+!dequeue_call(CallId)
   :  queued_call(Seq, Prio, CallId, Patient, Pos, Pathology, Risk)
   <- -queued_call(Seq, Prio, CallId, Patient, Pos, Pathology, Risk);
      +case(CallId, Patient, Pos, Pathology, Risk);
      .print("[CC] Dequeued ", CallId, " (", Risk, ", prio=", Prio, ") for ", Patient);
      !dispatch_nurse(CallId).

+!dequeue_call(_).

// Select the queued item with highest priority (Prio) and earliest sequence number (Seq)
+!pick_best_queued([Single], Single).

+!pick_best_queued([q(P1, S1, C1) | Tail], Best)
   <- !pick_best_queued(Tail, q(P2, S2, C2));
      !select_better_queued(q(P1, S1, C1), q(P2, S2, C2), Best).

+!select_better_queued(q(P1, S1, C1), q(P2, S2, _), q(P1, S1, C1))
   :  P1 > P2.

+!select_better_queued(q(P1, S1, C1), q(P2, S2, _), q(P1, S1, C1))
   :  P1 == P2 & S1 < S2.

+!select_better_queued(_, q(P2, S2, C2), q(P2, S2, C2)).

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
   :  case(CallId, _, _, _, yellow)
   <- .print("[CC] No free nurse for ", CallId, "; waiting for free nurse").

-!dispatch_nurse(CallId).

// Resume waiting yellow cases once a nurse becomes available
+!retry_unassigned_yellow_calls
   :  case(PendingCall, _, _, _, yellow)
      & not assigned_nurse(PendingCall, _)
   <- !dispatch_nurse(PendingCall).

+!retry_unassigned_yellow_calls.

// Central evaluation of the nurse follow-up report: promote to red or close case
+telecheck_report(CallId, Patient, Pos, Pathology, RawRisk)[source(Nurse)]
   :  case(CallId, Patient, _, _, yellow) & normalize_risk(RawRisk, red)
   <- .abolish(telecheck_report(CallId, Patient, Pos, Pathology, RawRisk)[source(Nurse)]);
      -busy_nurse(Nurse);
      .abolish(assigned_nurse(CallId, _));
      -+case(CallId, Patient, Pos, Pathology, red);
      .print("[CC] ", CallId, ": evaluated as RED after tele-check by ", Nurse, " (", Pathology, ")");
      !start_red_protocol(CallId);
      !retry_unassigned_yellow_calls;
      !process_priority_queue.

+telecheck_report(CallId, Patient, _, Pathology, RawRisk)[source(Nurse)]
   :  case(CallId, Patient, _, _, yellow) & normalize_risk(RawRisk, Normalized) & Normalized \== red
   <- .abolish(telecheck_report(CallId, Patient, _, Pathology, RawRisk)[source(Nurse)]);
      -busy_nurse(Nurse);
      .abolish(assigned_nurse(CallId, _));
      .abolish(case(CallId, _, _, _, _));
      .print("[CC] ", CallId, ": stabilized (", Normalized, ") after tele-check by ", Nurse);
      !retry_unassigned_yellow_calls;
      !process_priority_queue.

// Red Code Management (Ambulance Dispatch + Hospital CNP)
// If the red patient is already at a hospital location, skip ambulance pickup and run CNP for direct doctor handoff
+!start_red_protocol(CallId)
   :  case(CallId, Patient, Pos, Pathology, red)
      & hospital_pos(_, Pos)
   <- .print("[CC] ", CallId, ": patient ", Patient, " already at hospital position ", Pos, "; requesting direct admission");
      +direct_hospital_case(CallId);
      !!cnp_start(CallId, admission(CallId, Patient, Pathology, red, Pos), "hospital").

+!start_red_protocol(CallId)
   :  case(CallId, Patient, Pos, Pathology, red)
   <- .print("[CC] ", CallId, ": starting red protocol for ", Patient);
      !dispatch_ambulance(CallId);
      !maybe_start_cnp(CallId, Patient, Pos, Pathology).

+!maybe_start_cnp(CallId, Patient, Pos, Pathology)
   :  dispatched(CallId, _)
   <- !!cnp_start(CallId, admission(CallId, Patient, Pathology, red, Pos), "hospital").

+!maybe_start_cnp(_, _, _, _).

+!dispatch_ambulance(CallId)
   :  case(CallId, Patient, Pos, _, red)
   <- !claim_ambulance(CallId, Amb);
      -+patient_home(CallId, Patient, Pos);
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
   :  case(CallId, _, _, _, red) & not settled(CallId)
   <- .print("[CC] No ambulance available for ", CallId, "; waiting for free ambulance").

-!dispatch_ambulance(CallId).

// Restart unassigned red calls in FIFO order (earliest call sequence first) once an ambulance becomes free
+!retry_unassigned_red_calls
   :  .findall(PendingCall,
                (case(PendingCall, _, _, _, red)
                 & not settled(PendingCall)
                 & not dispatched(PendingCall, _)
                 & not direct_hospital_case(PendingCall)),
                PendingList)
      & not .empty(PendingList)
   <- !pick_earliest_call(PendingList, FirstCall);
      !start_red_protocol(FirstCall).

+!retry_unassigned_red_calls.

// Pick the call with the smallest sequence number
+!pick_earliest_call([Single], Single).

+!pick_earliest_call([C1 | Tail], Best)
   <- !pick_earliest_call(Tail, C2);
      !select_earlier_call(C1, C2, Best).

+!select_earlier_call(C1, C2, C1)
   :  call_seq(C1, N1) & call_seq(C2, N2) & N1 < N2.

+!select_earlier_call(_, C2, C2).

// Hospital CNP Callbacks (awarded/no-winner)
+!cnp_awarded(CallId, Hospital, admission(CallId, Patient, _, _, _))
   :  settled(CallId)
   <- .send(Hospital, tell, cancel_admission(CallId, Patient)).

// Direct doctor handoff when the patient is already at the hospital
+!cnp_awarded(CallId, Hospital, admission(CallId, Patient, Pathology, _, _))
   :  direct_hospital_case(CallId)
   <- -direct_hospital_case(CallId);
      +settled(CallId);
      -+admitted_to(CallId, Hospital);
      .print("[CC] ", CallId, ": direct handoff of ", Patient, " to doctors at ", Hospital);
      !handoff_to_doctors(CallId, Patient, Pathology, Hospital);
      .abolish(excluded(CallId, _));
      .abolish(case(CallId, _, _, _, _));
      .abolish(admitted_to(CallId, _));
      !process_priority_queue.

+!cnp_awarded(CallId, Hospital, admission(CallId, Patient, _, _, _))
   :  dispatched(CallId, Amb) & admitted_to(CallId, Previous) & Previous \== Hospital
   <- .print("[CC] ", CallId, ": rerouting from ", Previous, " to ", Hospital);
      .send(Previous, tell, cancel_admission(CallId, Patient));
      -+admitted_to(CallId, Hospital);
      .send(Amb, tell, transport_to(CallId, Hospital)).

+!cnp_awarded(CallId, Hospital, _)
   :  dispatched(CallId, Amb)
   <- -+admitted_to(CallId, Hospital);
      !send_hospital_pos(Amb, Hospital);
      .send(Amb, tell, transport_to(CallId, Hospital)).

+!send_hospital_pos(Amb, Hospital)
   :  hospital_pos(Hospital, pos(HX, HY))
   <- .send(Amb, tell, hospital_pos(Hospital, pos(HX, HY))).

+!send_hospital_pos(_, _).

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
      -mission_ref(CallId, Patient, _, Amb);
      -busy_amb(Amb);
      -+admitted_to(CallId, Hospital);
      .print("[CC] ", CallId, ": ", Patient, " delivered to ", Hospital, " by ", Amb);
      !handoff_to_doctors(CallId, Patient, Pathology, Hospital);
      .abolish(excluded(CallId, _));
      .abolish(case(CallId, _, _, _, _));
      .abolish(admitted_to(CallId, _));
      !retry_unassigned_red_calls;
      !process_priority_queue.

// --- Dynamic doctor load balancing (least-loaded free doctor) ---
+!ensure_doc_load(D)
   :  doc_load(D, _).

+!ensure_doc_load(D)
   <- +doc_load(D, 0).

+!bump_doc_load(D)
   :  doc_load(D, N)
   <- N1 = N + 1;
      -doc_load(D, N);
      +doc_load(D, N1).

+!bump_doc_load(D)
   <- +doc_load(D, 1).

+!init_docs_load([]).
+!init_docs_load([D | T])
   <- !ensure_doc_load(D);
      !init_docs_load(T).

// Hand off red-code patient to the least-loaded available doctor at the hospital
+!handoff_to_doctors(CallId, Patient, Pathology, Hospital)
   :  .findall(D, hospital_doctor(Hospital, D), Docs)
      & not .empty(Docs)
   <- !init_docs_load(Docs);
      !assign_least_loaded_doc(CallId, Patient, Pathology, Hospital, Docs).

// Last-resort fallback via DF if no hospital_doctor/2 belief was registered
+!handoff_to_doctors(CallId, Patient, Pathology, Hospital)
   :  .df_search("doctor", [Doc | _])
   <- !bump_doc_load(Doc);
      +treating_patient(Doc, CallId, Patient, Hospital);
      .send(Doc, achieve, treat_emergency(CallId, Patient, Pathology, Hospital)).

+!assign_least_loaded_doc(CallId, Patient, Pathology, Hospital, _)
   :  .findall(load(N, D),
                (hospital_doctor(Hospital, D) & not busy_doctor(D) & doc_load(D, N)),
                FreeDocs)
      & not .empty(FreeDocs)
   <- .min(FreeDocs, load(Load, Doc));
      !bump_doc_load(Doc);
      +busy_doctor(Doc);
      +treating_patient(Doc, CallId, Patient, Hospital);
      .print("[CC] ", CallId, ": assigning least-loaded doctor ", Doc, " (load=", Load, ") at ", Hospital, " for ", Patient);
      .send(Doc, achieve, treat_emergency(CallId, Patient, Pathology, Hospital)).

// Fallback if all hospital doctors are currently marked busy
+!assign_least_loaded_doc(CallId, Patient, Pathology, Hospital, [FallbackDoctor | _])
   <- !bump_doc_load(FallbackDoctor);
      +treating_patient(FallbackDoctor, CallId, Patient, Hospital);
      .print("[CC] ", CallId, ": all doctors busy at ", Hospital, "; assigning ", FallbackDoctor, " for ", Patient);
      .send(FallbackDoctor, achieve, treat_emergency(CallId, Patient, Pathology, Hospital)).

// Release hospital bed and doctor on discharge, and register patient for home return
+treatment_completed(CallId, Patient, Hospital)[source(_)]
   :  not discharge_handled(CallId)
   <- +discharge_handled(CallId);
      !release_doctor_and_bed(CallId, Patient, Hospital);
      !register_home_return(CallId, Patient, Hospital);
      -settled(CallId);
      .abolish(patient_home(CallId, Patient, _));
      .abolish(mission_ref(CallId, Patient, _, _));
      !drain_home_returns.

+!release_doctor_and_bed(CallId, Patient, Hospital)
   :  treating_patient(Doc, CallId, Patient, _)
   <- -busy_doctor(Doc);
      -treating_patient(Doc, CallId, Patient, _);
      .send(Hospital, tell, patient_discharged(CallId)).

+!release_doctor_and_bed(CallId, _, Hospital)
   <- .send(Hospital, tell, patient_discharged(CallId)).

+!register_home_return(CallId, Patient, Hospital)
   :  patient_home(CallId, Patient, Pos)
      & hospital_pos(Hospital, Pos)
   <- .print("[CC] ", CallId, ": ", Patient, " already at ", Hospital, " (", Pos, "); no home transport needed").

+!register_home_return(CallId, Patient, Hospital)
   :  patient_home(CallId, Patient, Pos)
      & not needs_home_return(Patient, _, _)
   <- +needs_home_return(Patient, Pos, Hospital);
      .print("[CC] ", CallId, ": registered home return for ", Patient, " -> ", Pos).

+!register_home_return(CallId, Patient, Hospital)
   :  home_addr(Patient, Pos)
      & not hospital_pos(Hospital, Pos)
      & not needs_home_return(Patient, _, _)
   <- +needs_home_return(Patient, Pos, Hospital);
      .print("[CC] ", CallId, ": registered home return from home_addr for ", Patient, " -> ", Pos).

+!register_home_return(_, _, _).

// Send one patient home when no red calls are pending/unassigned and an ambulance is free
@cc_drain_home_return[atomic]
+!drain_home_returns
   :  not has_pending_red
      & not has_unassigned_red
      & needs_home_return(Patient, Pos, Hospital)
      & .df_search("ambulance", Ambulances)
      & .findall(A, (.member(A, Ambulances) & not busy_amb(A)), [Amb | _])
   <- -needs_home_return(Patient, Pos, Hospital);
      +busy_amb(Amb);
      !send_home_return(Patient, Pos, Hospital, Amb).

+!drain_home_returns.

+!send_home_return(Patient, Pos, Hospital, Amb)
   :  hospital_pos(Hospital, HPos)
   <- +returning_patient(Amb, Patient);
      .print("[CC] ", Patient, ": sending ", Amb, " from ", Hospital, " (", HPos, ") to home ", Pos);
      .send(Amb, achieve, return_patient_home(Patient, Pos, HPos)).

+!send_home_return(Patient, Pos, Hospital, Amb)
   <- +returning_patient(Amb, Patient);
      .print("[CC] ", Patient, ": sending ", Amb, " from ", Hospital, " to home ", Pos);
      .send(Amb, achieve, return_patient_home(Patient, Pos, pos(15, 15))).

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

// When an ambulance finishes a home return, free it and drain the next patient if any
+returned_home(Patient, Pos)[source(Amb)]
   <- .abolish(returned_home(Patient, Pos)[source(Amb)]);
      .abolish(returning_patient(Amb, Patient));
      -busy_amb(Amb);
      .print("[CC] ", Patient, " back home at ", Pos);
      !retry_unassigned_red_calls;
      !process_priority_queue.

+returned_home(Patient, Pos)[source(_)]
   <- .abolish(returned_home(Patient, Pos)[source(_)]);
      .abolish(returning_patient(_, Patient));
      .print("[CC] ", Patient, " back home at ", Pos);
      !retry_unassigned_red_calls;
      !process_priority_queue.