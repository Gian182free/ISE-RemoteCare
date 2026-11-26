package remotecare.jason;

import jason.asSemantics.DefaultInternalAction;
import jason.asSemantics.TransitionSystem;
import jason.asSemantics.Unifier;
import jason.asSyntax.NumberTerm;
import jason.asSyntax.NumberTermImpl;
import jason.asSyntax.Term;
import remotecare.model.general.Position;

/**
 * Jason internal action that computes spatial distance between two coordinates
 * using {@link Position#manhattanDistanceTo(Position)}.
 * Usage: remotecare.actions.distance(X1, Y1, X2, Y2, Dist)
 */
public final class distance extends DefaultInternalAction {

    @Override
    public int getMinArgs() {
        return 5;
    }

    @Override
    public int getMaxArgs() {
        return 5;
    }

    @Override
    public Object execute(final TransitionSystem ts, final Unifier un, final Term[] args) throws Exception {
        final int x1 = (int) ((NumberTerm) args[0]).solve();
        final int y1 = (int) ((NumberTerm) args[1]).solve();
        final int x2 = (int) ((NumberTerm) args[2]).solve();
        final int y2 = (int) ((NumberTerm) args[3]).solve();

        final Position start = new Position(x1, y1);
        final Position target = new Position(x2, y2);
        final int dist = start.manhattanDistanceTo(target);

        return un.unifies(args[4], new NumberTermImpl(dist));
    }
}