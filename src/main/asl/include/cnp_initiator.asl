// Contract Net Protocol (CNP) initiator for load-balanced hospital allocation.

cnp_seq(0).

@cnp_next_id[atomic]
+!next_cnp_id(CnpId)
   :  cnp_seq(N)
   <- -+cnp_seq(N + 1);
      CnpId = N + 1.

+!cnp_start(CallId, Task, ServiceName)
   <- !next_cnp_id(CnpId);
      !!cnp_round(CnpId, CallId, Task, ServiceName).

+!cnp_round(CnpId, CallId, Task, ServiceName)
   <- .df_search(ServiceName, Found);
      .findall(H, (.member(H, Found) & not excluded(CallId, H)), Eligible);
      !cnp_announce(CnpId, CallId, Task, Eligible).

-!cnp_round(CnpId, CallId, Task, _)
   <- !cnp_cleanup(CnpId);
      !cnp_no_winner(CallId, Task).

+!cnp_announce(CnpId, CallId, Task, [])
   <- !cnp_cleanup(CnpId);
      !cnp_no_winner(CallId, Task).

+!cnp_announce(CnpId, CallId, Task, Participants)
   <- .print("[CNP] Round ", CnpId, " for ", CallId, " -> ", Participants);
      .abolish(propose(CnpId, _)[source(_)]);
      .abolish(refuse(CnpId, _)[source(_)]);
      .send(Participants, tell, cfp(CnpId, Task));
      ?cnp_deadline(Deadline);
      .wait(Deadline);
      !cnp_award(CnpId, CallId, Task).

+!cnp_award(CnpId, CallId, Task)
   <- .findall(offer(Cost, H), propose(CnpId, Cost)[source(H)], Offers);
      if (.empty(Offers)) {
         !cnp_cleanup(CnpId);
         !cnp_no_winner(CallId, Task);
      } else {
         .min(Offers, offer(Best, Winner));
         .print("[CNP] ", CallId, " awarded to ", Winner, " (cost ", Best, ")");
         .send(Winner, tell, accept_proposal(CnpId, Task));
         .findall(L, (propose(CnpId, _)[source(L)] & L \== Winner), Losers);
         .send(Losers, tell, reject_proposal(CnpId));
         !cnp_cleanup(CnpId);
         !cnp_awarded(CallId, Winner, Task);
      }.

+!cnp_cleanup(CnpId)
   <- .abolish(refuse(CnpId, _)[source(_)]);
      .abolish(propose(CnpId, _)[source(_)]).