% STRIPS Forward Planning Engine for RemoteCare

plan(State, Goals, Plan) :-
    plan_forward(State, Goals, [State], 10, Plan).

plan_forward(State, Goals, _, _, []) :-
    satisfied(State, Goals), !.

plan_forward(State, Goals, Visited, MaxDepth, [Action | RestOfPlan]) :-
    MaxDepth > 0,
    action(Action, Preconditions, AddList, DeleteList),
    preconditions_hold(Preconditions, State),
    apply_action_lists(State, AddList, DeleteList, NextState),
    NextState \= State,
    \+ member(NextState, Visited),
    NextDepth is MaxDepth - 1,
    plan_forward(NextState, Goals, [NextState | Visited], NextDepth, RestOfPlan).

preconditions_hold([], _).
preconditions_hold([\+ Cond | Rest], State) :- !,
    \+ member(Cond, State),
    preconditions_hold(Rest, State).
preconditions_hold([Cond | Rest], State) :-
    member(Cond, State),
    preconditions_hold(Rest, State).

% Check if all goals are satisfied in the current state
satisfied(State, Goals) :-
    subset(Goals, State).

% Apply action: remove DeleteList and add AddList (without duplicates)
apply_action_lists(State, AddList, DeleteList, NextState) :-
    subtract_list(State, DeleteList, TempState),
    union_list(TempState, AddList, NextState).

% Subset utility predicate
subset([], _).
subset([H | T], List) :-
    member(H, List),
    subset(T, List).

% Safe list subtraction for tuProlog compatibility
subtract_list([], _, []).
subtract_list([H | T], ListToSubtract, Result) :-
    member(H, ListToSubtract), !,
    subtract_list(T, ListToSubtract, Result).
subtract_list([H | T], ListToSubtract, [H | Result]) :-
    subtract_list(T, ListToSubtract, Result).

% Safe list union for tuProlog compatibility
union_list([], L, L).
union_list([H | T], L, Result) :-
    member(H, L), !,
    union_list(T, L, Result).
union_list([H | T], L, [H | Result]) :-
    union_list(T, L, Result).