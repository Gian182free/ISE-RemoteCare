// Ambulance agent: registers on the DF, handles patient pickup, hospital
// transport, returning treated patients home, and returning to base.

!init_ambulance.

+!init_ambulance
   :  .my_name(Me) & at(pos(X, Y))
   <- +my_pos(X, Y);
      +base_pos(X, Y);
      .df_register("ambulance");
      .print("[AMB] ", Me, " registered at pos(", X, ",", Y, ")").

+!init_ambulance
   <- .wait(200);
      !init_ambulance.

+at(pos(X, Y))
   <- -+my_pos(X, Y).

+hospital_pos(Hospital, pos(HX, HY))[source(control_center)]
   <- -+hospital_pos(Hospital, pos(HX, HY)).

+!pickup(CallId, Patient, pos(PX, PY))[source(control_center)]
   :  .my_name(Me)
   <- -returning_to_base;
      +active_mission(CallId, Patient, pos(PX, PY));
      .print("[AMB] ", Me, " heading to ", Patient, " at pos(", PX, ",", PY, ") for ", CallId);
      move_to(PX, PY);
      !wait_reach(PX, PY);
      -+my_pos(PX, PY);
      board_patient(Patient);
      .print("[AMB] ", Me, " picked up ", Patient, " (", CallId, "); awaiting hospital assignment");
      !await_and_deliver(CallId, Patient).

-!pickup(CallId, Patient, _)[source(control_center)]
   <- .abolish(active_mission(CallId, Patient, _));
      .send(control_center, tell, pickup_failed(CallId)).

+transport_to(CallId, Hospital)[source(control_center)]
   <- .abolish(transport_to(CallId, Hospital)[source(control_center)]);
      -+target_hospital(CallId, Hospital);
      .print("[AMB] ", CallId, " rerouted/assigned to ", Hospital).

+!await_and_deliver(CallId, Patient)
   :  target_hospital(CallId, Hospital) & .my_name(Me)
   <- .print("[AMB] ", Me, " transporting ", Patient, " (", CallId, ") to ", Hospital);
      if (hospital_pos(Hospital, pos(HX, HY))) {
         move_to(HX, HY);
         !wait_reach(HX, HY);
         -+my_pos(HX, HY);
         dropoff_patient(Patient, HX, HY);
      } else {
         .wait(500);
      };
      .abolish(target_hospital(CallId, Hospital));
      .abolish(active_mission(CallId, Patient, _));
      .print("[AMB] ", Me, " delivered ", Patient, " (", CallId, ") to ", Hospital, "; awaiting discharge or new dispatch");
      .send(control_center, tell, delivered(CallId, Hospital)).

+!await_and_deliver(CallId, Patient)
   <- .wait(200);
      !await_and_deliver(CallId, Patient).

-!await_and_deliver(CallId, Patient)
   :  target_hospital(CallId, Hospital)
   <- .abolish(target_hospital(CallId, Hospital));
      .abolish(active_mission(CallId, Patient, _));
      .send(control_center, tell, transport_failed(CallId, Hospital)).

+!return_patient_home(Patient, pos(PX, PY), pos(HX, HY))[source(control_center)]
   :  .my_name(Me)
   <- -returning_to_base;
      .print("[AMB] ", Me, " picking up ", Patient, " at hospital (", HX, ",", HY, ") to return home (", PX, ",", PY, ")");
      move_to(HX, HY);
      !wait_reach(HX, HY);
      -+my_pos(HX, HY);
      board_patient(Patient);
      move_to(PX, PY);
      !wait_reach(PX, PY);
      -+my_pos(PX, PY);
      dropoff_patient(Patient, PX, PY);
      .send(control_center, tell, returned_home(Patient, pos(PX, PY)));
      .print("[AMB] ", Me, " returned ", Patient, " home at (", PX, ",", PY, ")");
      !return_to_base.

+!return_to_base
   :  base_pos(BX, BY) & my_pos(BX, BY) & .my_name(Me)
   <- -returning_to_base;
      .print("[AMB] ", Me, " at base (", BX, ",", BY, ")").

+!return_to_base
   :  base_pos(BX, BY) & .my_name(Me)
   <- +returning_to_base;
      .print("[AMB] ", Me, " returning to base (", BX, ",", BY, ")");
      move_to(BX, BY);
      !wait_reach(BX, BY);
      -+my_pos(BX, BY);
      -returning_to_base.

+!return_to_base
   <- true.

+!wait_reach(TX, TY)
   :  my_pos(TX, TY)
   <- true.

+!wait_reach(TX, TY)
   :  at(pos(CX, CY))
   <- -+my_pos(CX, CY);
      if (CX == TX & CY == TY) {
         true;
      } else {
         .wait(250);
         !wait_reach(TX, TY);
      }.

+!wait_reach(TX, TY)
   <- .wait(250);
      !wait_reach(TX, TY).