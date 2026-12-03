package Model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Game state and turn order. Players act in the order they were added.
 * Regular sixes can grant another roll. The third consecutive six is canceled.
 * Finished players are skipped; play ends once only one player remains unfinished.
 */
public final class Game {

    private final List<Player> players;
    private final GameDie regularDie;
    private final GameDie multiplierDie;
    private final GameDie ultraBoostDie;
    private final Random eventRandom;
    private final BoardGeometry boardGeometry;
    private final List<Player> finishOrder = new ArrayList<>();
    private final Set<Player> skipNextTurn = new HashSet<>();
    private final Deque<SuspendedRoll> suspendedRolls = new ArrayDeque<>();
    private boolean over;
    private int scheduledIndex;
    private Player currentPlayer;
    private int turnNumber = 1;
    private DiceRoll lastDiceRoll;
    private boolean movePending;
    private int consecutiveSixes;
    private Question pendingQuestion;
    private Piece questionedPiece;
    private List<Piece> surpriseTargets = List.of();
    private Player bonusRecipient;
    private boolean extraUltraBoostRoll;
    private boolean lastRollUsedBonus;
    private String moveMessage = "";

    /** A Regular six can leave a roll to resume after another player's surprise bonus. */
    private record SuspendedRoll(Player player, int consecutiveSixes) { }

    private Game(List<Player> players, GameDie regularDie, GameDie multiplierDie) {
        this(players, regularDie, multiplierDie, new UltraBoostDiceCreator().createDice(), new Random());
    }

    Game(List<Player> players, GameDie regularDie, GameDie multiplierDie, GameDie ultraBoostDie,
         Random eventRandom) {
        this.players = List.copyOf(players);
        this.currentPlayer = this.players.get(0);
        this.boardGeometry = players.get(0).getBoardGeometry();
        if (regularDie == null
                || (boardGeometry.getDifficulty().getMultiplierDieName() != null) != (multiplierDie != null)) {
            throw new IllegalArgumentException("Dice must match the game difficulty.");
        }
        this.regularDie = regularDie;
        this.multiplierDie = multiplierDie;
        this.ultraBoostDie = ultraBoostDie;
        this.eventRandom = eventRandom;
    }

    public static Game start(GameConfig config) {
        return start(config, new RegularDiceCreator().createDice());
    }

    /** Starts a game with the supplied Regular die and the difficulty's multiplier die. */
    public static Game start(GameConfig config, Dice dice) {
        if (dice == null) {
            throw new IllegalArgumentException("Dice are required.");
        }
        List<Player> players = MatchSetup.createPlayers(config);
        return new Game(players, dice, config.getDifficultyLevel().createMultiplierDie());
    }

    static Game start(GameConfig config, GameDie regularDie, GameDie multiplierDie) {
        return new Game(MatchSetup.createPlayers(config), regularDie, multiplierDie);
    }

    static Game start(GameConfig config, GameDie regularDie, GameDie multiplierDie, Random boardRandom) {
        return new Game(MatchSetup.createPlayers(config, boardRandom), regularDie, multiplierDie);
    }

    public BoardGeometry getBoardGeometry() {
        return boardGeometry;
    }

    public List<Player> getPlayers() {
        return players;
    }

    public Player getCurrentPlayer() {
        return currentPlayer;
    }

    public int getTurnNumber() {
        return turnNumber;
    }

    public int getLastRoll() {
        return lastDiceRoll == null ? 0 : lastDiceRoll.regularValue();
    }

    public DiceRoll getLastDiceRoll() {
        return lastDiceRoll;
    }

    public boolean isMovePending() {
        return movePending || pendingQuestion != null || !surpriseTargets.isEmpty();
    }

    public Question getPendingQuestion() { return pendingQuestion; }

    public Player getQuestionPlayer() {
        return questionedPiece == null ? null : questionedPiece.getOwner();
    }

    public String getMoveMessage() { return moveMessage; }

    public String getLastMultiplierDieName() {
        return lastRollUsedBonus ? "UltraBoost" : boardGeometry.getDifficulty().getMultiplierDieName();
    }

    public boolean isOver() {
        return over;
    }

    /** Finish order followed by the remaining player once the game ends. */
    public List<Player> getRankings() {
        List<Player> rankings = new ArrayList<>(finishOrder);
        if (over) {
            for (Player player : players) {
                if (!rankings.contains(player)) rankings.add(player);
            }
        }
        return List.copyOf(rankings);
    }

    public RollOutcome roll() {
        if (over) {
            return RollOutcome.rejected("The game has ended.");
        }
        if (isMovePending()) {
            return RollOutcome.rejected("Finish the current move before rolling again.");
        }
        lastRollUsedBonus = extraUltraBoostRoll;
        extraUltraBoostRoll = false;
        if (lastRollUsedBonus) consecutiveSixes = 0;
        int regularValue = regularDie.roll();
        GameDie activeMultiplier = lastRollUsedBonus ? ultraBoostDie : multiplierDie;
        int multiplierValue = activeMultiplier == null ? 0 : activeMultiplier.roll();
        lastDiceRoll = new DiceRoll(regularValue, multiplierValue);
        consecutiveSixes = regularValue == 6 ? consecutiveSixes + 1 : 0;
        if (consecutiveSixes == 3) {
            return passTurn("Third consecutive six. This roll is canceled.");
        }

        if (legalMoves(lastDiceRoll).isEmpty()) {
            if (regularValue == 6 && !allUnfinishedPiecesOvershootHome(lastDiceRoll)) {
                return RollOutcome.noMove(lastDiceRoll, "No legal move. Roll again for the Regular six.");
            }
            return passTurn("No legal move for " + getCurrentPlayer().getName() + ".");
        }
        movePending = true;
        return RollOutcome.pending(lastDiceRoll, "Select one of your highlighted pieces.");
    }

    public ActionResult move(Piece piece) {
        if (over) {
            return ActionResult.GAME_OVER;
        }
        if (pendingQuestion != null) {
            return ActionResult.ANSWER_QUESTION;
        }
        if (!surpriseTargets.isEmpty()) {
            return moveSurpriseTarget(piece);
        }
        if (!movePending) {
            return ActionResult.NO_PENDING_MOVE;
        }
        if (piece == null || piece.getOwner() != getCurrentPlayer()) {
            return ActionResult.NOT_YOUR_PIECE;
        }
        MovementRules.Move move = legalMoves(lastDiceRoll).get(piece);
        if (move == null) {
            return ActionResult.ILLEGAL_MOVE;
        }

        movePending = false;
        moveMessage = "";
        placeAndCapture(piece, move.destination());
        resolveLanding(piece);
        finishMoveIfResolved();
        return ActionResult.OK;
    }

    private void resolveLanding(Piece piece) {
        if (piece.getLocation() != PieceLocation.TRACK) return;
        BoardGeometry.SpecialSquare square = boardGeometry.getSpecialSquare(piece.getTrackIndex());
        if (square == null) return;

        switch (square) {
            case EASY_QUESTION -> askQuestion(piece, Difficulty.EASY);
            case MEDIUM_QUESTION -> askQuestion(piece, Difficulty.MEDIUM);
            case HARD_QUESTION -> askQuestion(piece, Difficulty.HARD);
            case SURPRISE -> applySurprise(piece, SurpriseEffect.fromDraw(eventRandom.nextInt(10)));
            case STAR -> { }
        }
    }

    private void askQuestion(Piece piece, Difficulty difficulty) {
        pendingQuestion = QuestionBank.pick(difficulty, eventRandom);
        questionedPiece = piece;
    }

    /** Submit a choice index, or -1 when the question is dismissed. */
    public ActionResult answerQuestion(int choice) {
        if (pendingQuestion == null || choice < -1 || choice >= pendingQuestion.getChoices().size()) {
            return ActionResult.INVALID_ANSWER;
        }
        boolean correct = pendingQuestion.isCorrect(choice);
        int steps = pendingQuestion.steps();
        Piece piece = questionedPiece;
        pendingQuestion = null;
        questionedPiece = null;
        moveByEffect(piece, correct ? steps : -steps, correct ? "Correct answer." : "Incorrect or skipped answer.");
        finishMoveIfResolved();
        return ActionResult.OK;
    }

    private void applySurprise(Piece piece, SurpriseEffect effect) {
        Player recipient = piece.getOwner();
        String name = recipient.getName();
        switch (effect) {
            case FINAL_HOME -> {
                placeAndCapture(piece, piece.maxProgress());
                moveMessage = "Surprise! " + name + " sent a piece to final home.";
            }
            case MOVE_OPPONENT_BACK -> {
                surpriseTargets = players.stream()
                        .filter(player -> player != recipient)
                        .flatMap(player -> player.getPieces().stream())
                        .filter(target -> target.getProgress() > 0 && !target.isFinished())
                        .toList();
                moveMessage = surpriseTargets.isEmpty() ? "Surprise! No opponent piece can retreat."
                        : "Surprise! " + name + ", choose a highlighted opponent piece.";
            }
            case RETURN_TO_CASTLE -> {
                piece.returnToCastle();
                moveMessage = "Surprise! " + name + " sent a piece back to its castle.";
            }
            case MOVE_BACK_THREE -> moveByEffect(piece, -3, "Surprise! " + name + ".");
            case SKIP_NEXT_TURN -> {
                skipNextTurn.add(recipient);
                moveMessage = "Surprise! " + name + " will skip their next turn.";
            }
            case EXTRA_ULTRABOOST -> {
                bonusRecipient = recipient;
                moveMessage = "Surprise! " + name + ", roll with Regular and UltraBoost.";
            }
        }
    }

    private ActionResult moveSurpriseTarget(Piece piece) {
        if (piece == null || !surpriseTargets.contains(piece)) return ActionResult.CHOOSE_OPPONENT_PIECE;
        int value = regularDie.roll();
        surpriseTargets = List.of();
        moveByEffect(piece, -((value + 1) / 2), "Surprise roll: " + value + ".");
        finishMoveIfResolved();
        return ActionResult.OK;
    }

    /** Effect movement follows the same landing rules as a dice move. */
    private void moveByEffect(Piece piece, int steps, String message) {
        int start = piece.getProgress();
        MovementRules.Move move = MovementRules.evaluate(piece, 1, steps, opponentBlocks(piece.getOwner()));
        if (move == null) {
            moveMessage = movementMessage(message, 0);
            return;
        }
        placeAndCapture(piece, move.destination());
        moveMessage = movementMessage(message, move.destination() - start);
        resolveLanding(piece);
    }

    private static String movementMessage(String message, int moved) {
        if (moved == 0) return message + " No legal movement.";
        return message + " " + (moved > 0 ? "Forward " : "Back ") + Math.abs(moved)
                + (Math.abs(moved) == 1 ? " step." : " steps.");
    }

    private void finishMoveIfResolved() {
        if (over || isMovePending()) return;

        boolean keepsRoll = lastDiceRoll.regularValue() == 6 && !currentPlayer.isFinished();
        if (bonusRecipient != null) {
            if (currentPlayer != bonusRecipient) {
                if (keepsRoll) suspendedRolls.push(new SuspendedRoll(currentPlayer, consecutiveSixes));
                currentPlayer = bonusRecipient;
                turnNumber++;
            }
            bonusRecipient = null;
            extraUltraBoostRoll = true;
        } else if (!keepsRoll) {
            advanceTurn();
        }
    }

    private void placeAndCapture(Piece piece, int destination) {
        piece.placeAtProgress(destination);
        captureOpponent(piece);
        if (piece.isFinished() && piece.getOwner().isFinished()) {
            finishOrder.add(piece.getOwner());
            over = finishOrder.size() == players.size() - 1;
        }
    }

    private void captureOpponent(Piece moved) {
        if (moved.getLocation() != PieceLocation.TRACK
                || boardGeometry.isProtectedSquare(moved.getTrackIndex())) {
            return;
        }
        List<Piece> opponents = new ArrayList<>();
        for (Player player : players) {
            if (player == moved.getOwner()) continue;
            for (Piece piece : player.getPieces()) {
                if (piece.getLocation() == PieceLocation.TRACK
                        && piece.getTrackIndex() == moved.getTrackIndex()) {
                    opponents.add(piece);
                }
            }
        }
        if (opponents.size() == 1) {
            opponents.get(0).returnToCastle();
        }
    }

    public List<Piece> getLegalPieces() {
        if (!movePending) {
            return surpriseTargets;
        }
        return List.copyOf(legalMoves(lastDiceRoll).keySet());
    }

    private Map<Piece, MovementRules.Move> legalMoves(DiceRoll roll) {
        Set<GridPoint> blocks = opponentBlocks(getCurrentPlayer());
        Map<Piece, MovementRules.Move> full = new LinkedHashMap<>();
        Map<Piece, MovementRules.Move> partial = new LinkedHashMap<>();
        for (Piece piece : getCurrentPlayer().getPieces()) {
            MovementRules.Move move = MovementRules.evaluate(
                    piece, roll.regularValue(), movementSteps(piece, roll), blocks);
            if (move != null) {
                (move.full() ? full : partial).put(piece, move);
            }
        }
        return full.isEmpty() ? partial : full;
    }

    private boolean allUnfinishedPiecesOvershootHome(DiceRoll roll) {
        return getCurrentPlayer().getPieces().stream()
                .filter(piece -> !piece.isFinished())
                .allMatch(piece -> piece.getLocation() != PieceLocation.CASTLE
                        && movementSteps(piece, roll) > piece.maxProgress() - piece.getProgress());
    }

    private static int movementSteps(Piece piece, DiceRoll roll) {
        return piece.getLocation() == PieceLocation.HOME ? roll.regularValue() : roll.movementSteps();
    }

    private Set<GridPoint> opponentBlocks(Player mover) {
        Set<GridPoint> blocks = new HashSet<>();
        for (Player player : players) {
            if (player == mover) continue;
            Set<GridPoint> occupied = new HashSet<>();
            for (Piece piece : player.getPieces()) {
                GridPoint square = BoardGeometry.cellFor(piece);
                if (!occupied.add(square)) {
                    blocks.add(square);
                }
            }
        }
        return blocks;
    }

    private RollOutcome passTurn(String reason) {
        advanceTurn();
        return RollOutcome.noMove(lastDiceRoll, reason + " Turn passes to " + getCurrentPlayer().getName() + ".");
    }

    private void advanceTurn() {
        while (!suspendedRolls.isEmpty()) {
            SuspendedRoll suspended = suspendedRolls.pop();
            if (!suspended.player().isFinished()) {
                currentPlayer = suspended.player();
                consecutiveSixes = suspended.consecutiveSixes();
                turnNumber++;
                return;
            }
        }
        consecutiveSixes = 0;
        do {
            scheduledIndex = (scheduledIndex + 1) % players.size();
            currentPlayer = players.get(scheduledIndex);
        } while (currentPlayer.isFinished() || skipNextTurn.remove(currentPlayer));
        turnNumber++;
    }
}
