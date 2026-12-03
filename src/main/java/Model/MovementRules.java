package Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A castle piece leaves only on a roll of 6 and stops on
 * the coloured start square. A piece already on the route moves by the calculated
 * step count. A matching arrow leads to the next inner track or to the six-square home lane.
 * A move that would pass the final home square is illegal.
 *
 * <p>Game resolves captures and protected squares after movement.
 */
public final class MovementRules {

    private MovementRules() {
    }

    public static boolean isLegal(Piece piece, int dice) {
        return isLegal(piece, dice, dice);
    }

    private static boolean isLegal(Piece piece, int regularValue, int steps) {
        if (piece == null || regularValue < 1 || regularValue > 6) {
            return false;
        }
        if (piece.getLocation() == PieceLocation.CASTLE) {
            return regularValue == 6;
        }
        return steps > 0 && steps <= piece.maxProgress() - piece.getProgress();
    }

    public static void apply(Piece piece, int dice) {
        apply(piece, dice, dice);
    }

    private static void apply(Piece piece, int regularValue, int steps) {
        if (!isLegal(piece, regularValue, steps)) {
            throw new IllegalArgumentException("Illegal move.");
        }
        if (piece.getLocation() == PieceLocation.CASTLE) {
            piece.exitCastleToStart();
            return;
        }
        piece.placeAtProgress(piece.getProgress() + steps);
    }

    /** A missing candidate means the piece cannot move. */
    record Move(int destination, boolean full) {
        /** Castle slot or starting square, followed by every entered route square. */
        List<GridPoint> path(Piece piece) {
            BoardGeometry geometry = piece.getOwner().getBoardGeometry();
            PlayerColor color = piece.getOwner().getColor();
            List<GridPoint> path = new ArrayList<>();
            path.add(BoardGeometry.cellFor(piece));
            int start = piece.getProgress();
            int direction = Integer.compare(destination, start);
            for (int progress = start; progress != destination;) {
                progress += direction;
                path.add(geometry.routeCell(color, progress));
            }
            return List.copyOf(path);
        }
    }

    /** Evaluates signed movement along the existing route without changing the piece. */
    static Move evaluate(Piece piece, int regularValue, int steps, Set<GridPoint> opponentBlocks) {
        Player owner = piece.getOwner();
        BoardGeometry geometry = owner.getBoardGeometry();
        PlayerColor color = owner.getColor();
        if (piece.getLocation() == PieceLocation.CASTLE) {
            return regularValue == 6 && !opponentBlocks.contains(geometry.routeCell(color, 0))
                    ? new Move(0, true) : null;
        }

        int start = piece.getProgress();
        if (steps == 0 || steps < -start || steps > piece.maxProgress() - start) {
            return null;
        }
        int destination = start + steps;
        int direction = Integer.signum(steps);
        // Only entered squares block movement. A piece sharing the origin may leave.
        for (int progress = start; progress != destination;) {
            int next = progress + direction;
            if (opponentBlocks.contains(geometry.routeCell(color, next))) {
                return progress == start ? null : new Move(progress, false);
            }
            progress = next;
        }
        return new Move(destination, true);
    }
}
