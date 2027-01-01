package Model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BiFunction;

import static Model.GameplayEvent.Travel.*;
import static Model.GameplayEvent.Type.*;

/**
 * Game state and turn order. Players act in the order they were added.
 * Regular sixes can grant another roll. The third consecutive six is canceled.
 * Finished players are skipped; play ends once only one player remains
 * unfinished.
 */
public final class Game implements GameSubject {

    private final List<GameObserver> observers = new ArrayList<>();
    private final List<Player> players;
    private final GameDie regularDie;
    private final GameDie multiplierDie;
    private final GameDie ultraBoostDie;
    private final Random eventRandom;
    private final BiFunction<Difficulty, Random, Question> questionBank;
    private final BoardGeometry boardGeometry;
    private final List<Player> finishOrder = new ArrayList<>();
    private final Set<Player> skipNextTurn = new HashSet<>();
    private final Deque<SuspendedRoll> suspendedRolls = new ArrayDeque<>();
    private final List<GameplayEvent> actionEvents = new ArrayList<>();
    private boolean over;
    private int scheduledIndex;
    private Player currentPlayer;
    private int turnNumber = 1;
    private DiceRoll lastDiceRoll;
    private boolean movePending;
    private int consecutiveSixes;
    private Question pendingQuestion;
    private Piece questionedPiece;
    private Player surpriseChooser;
    private List<Piece> surpriseTargets = List.of();
    private Player bonusRecipient;
    private boolean extraUltraBoostRoll;
    private boolean lastRollUsedBonus;
    private String moveMessage = "";

    /**
     * A Regular six can leave a roll to resume after another player's surprise
     * bonus.
     */
    private record SuspendedRoll(Player player, int consecutiveSixes) {
    }

    private Game(List<Player> players, GameDie regularDie, GameDie multiplierDie) {
        this(players, regularDie, multiplierDie, new UltraBoostDiceCreator().createDice(), new Random());
    }

    Game(List<Player> players, GameDie regularDie, GameDie multiplierDie, GameDie ultraBoostDie,
            Random eventRandom) {
        this(players, regularDie, multiplierDie, ultraBoostDie, eventRandom, QuestionBank::pick);
    }

    Game(List<Player> players, GameDie regularDie, GameDie multiplierDie, GameDie ultraBoostDie,
            Random eventRandom, BiFunction<Difficulty, Random, Question> questionBank) {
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
        this.questionBank = questionBank;
    }

    public static Game start(GameConfig config) {
        return start(config, new RegularDiceCreator().createDice());
    }

    /**
     * Starts a game with the supplied Regular die and the difficulty's multiplier
     * die.
     */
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

    public Question getPendingQuestion() {
        return pendingQuestion;
    }

    public Player getQuestionPlayer() {
        return questionedPiece == null ? null : questionedPiece.getOwner();
    }

    public String getMoveMessage() {
        return moveMessage;
    }

    public String getLastMultiplierDieName() {
        return lastRollUsedBonus ? "UltraBoost" : boardGeometry.getDifficulty().getMultiplierDieName();
    }

    public boolean isOver() {
        return over;
    }

    public boolean isExtraRollReady() {
        return getPendingExtraRoll() != PendingExtraRoll.NONE;
    }

    public enum PendingExtraRoll { NONE, SIX, SURPRISE }

    /** Describes the next available roll independently of the dice already rolled. */
    public PendingExtraRoll getPendingExtraRoll() {
        if (over || isMovePending()) return PendingExtraRoll.NONE;
        if (extraUltraBoostRoll) return PendingExtraRoll.SURPRISE;
        return consecutiveSixes > 0 ? PendingExtraRoll.SIX : PendingExtraRoll.NONE;
    }

    /**
     * The latest command's events, in the order in which gameplay resolved them.
     */
    public List<GameplayEvent> getActionEvents() {
        return List.copyOf(actionEvents);
    }

    /** Finish order followed by the remaining player once the game ends. */
    public List<Player> getRankings() {
        List<Player> rankings = new ArrayList<>(finishOrder);
        if (over) {
            for (Player player : players) {
                if (!rankings.contains(player))
                    rankings.add(player);
            }
        }
        return List.copyOf(rankings);
    }

    @Override
    public void addObserver(GameObserver observer) {
        if (observer != null && !observers.contains(observer)) {
            observers.add(observer);
        }
    }

    @Override
    public void removeObserver(GameObserver observer) {
        observers.remove(observer);
    }

    @Override
    public void notifyObservers() {
        for (GameObserver observer : List.copyOf(observers)) {
            observer.update(this);
        }
    }

    public RollOutcome roll() {
        actionEvents.clear();

        if (over) {
            return RollOutcome.rejected("The game has ended.");
        }

        if (isMovePending()) {
            return RollOutcome.rejected("Finish the current move before rolling again.");
        }

        lastRollUsedBonus = extraUltraBoostRoll;
        extraUltraBoostRoll = false;

        if (lastRollUsedBonus)
            consecutiveSixes = 0;

        int regularValue = regularDie.roll();
        GameDie activeMultiplier = lastRollUsedBonus ? ultraBoostDie : multiplierDie;
        int multiplierValue = activeMultiplier == null ? 0 : activeMultiplier.roll();

        lastDiceRoll = new DiceRoll(regularValue, multiplierValue);
        consecutiveSixes = regularValue == 6 ? consecutiveSixes + 1 : 0;

        if (consecutiveSixes == 3) {
            advanceTurn();

            notifyObservers();

            return RollOutcome.canceled(lastDiceRoll,
                    "Third consecutive six. This roll is canceled. Turn passes to " + currentPlayer.getName() + ".");
        }

        if (legalMoves(lastDiceRoll).isEmpty()) {
            if (regularValue == 6 && !allUnfinishedPiecesOvershootHome(lastDiceRoll)) {

                notifyObservers();

                return RollOutcome.noMove(lastDiceRoll, "No legal move. Roll again for the Regular six.");
            }

            RollOutcome outcome = passTurn("No legal move for " + getCurrentPlayer().getName() + ".");

            notifyObservers();

            return outcome;
        }

        movePending = true;

        notifyObservers();

        return RollOutcome.pending(lastDiceRoll, "Select one of your highlighted pieces.");
    }

    public ActionResult move(Piece piece) {
        actionEvents.clear();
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
        placeOnRoute(piece, move);
        resolveLanding(piece);
        finishMoveIfResolved();

        notifyObservers();

        return ActionResult.OK;
    }

    private void resolveLanding(Piece piece) {
        if (piece.getLocation() != PieceLocation.TRACK)
            return;
        BoardGeometry.SpecialSquare square = boardGeometry.getSpecialSquare(piece.getTrackIndex());
        if (square == null)
            return;

        switch (square) {
            case EASY_QUESTION -> askQuestion(piece, Difficulty.EASY);
            case MEDIUM_QUESTION -> askQuestion(piece, Difficulty.MEDIUM);
            case HARD_QUESTION -> askQuestion(piece, Difficulty.HARD);
            case SURPRISE -> applySurprise(piece, SurpriseEffect.fromDraw(eventRandom.nextInt(10)));
            case STAR -> {
            }
        }
    }

    private void askQuestion(Piece piece, Difficulty difficulty) {
        try {
            pendingQuestion = questionBank.apply(difficulty, eventRandom);
        } catch (LudoDatabase.StorageException exception) {
            noteSkippedQuestion("The question bank is temporarily unavailable.");
            return;
        }
        if (pendingQuestion == null) {
            noteSkippedQuestion("No " + difficulty.getDisplayName().toLowerCase(Locale.ROOT)
                    + " questions are available.");
            return;
        }
        questionedPiece = piece;
        actionEvents.add(new GameplayEvent.Cue(QUESTION, BoardGeometry.cellFor(piece), "", null, piece.getOwner()));
    }

    private void noteSkippedQuestion(String message) {
        moveMessage = moveMessage.isEmpty() ? message : moveMessage + " " + message;
    }

    /** Submit a confirmed zero-based choice index. */
    public ActionResult answerQuestion(int choice) {
        actionEvents.clear();
        if (pendingQuestion == null || choice < 0 || choice >= pendingQuestion.getChoices().size()) {
            return ActionResult.INVALID_ANSWER;
        }
        boolean correct = pendingQuestion.isCorrect(choice);
        int steps = pendingQuestion.steps();
        Piece piece = questionedPiece;
        pendingQuestion = null;
        questionedPiece = null;
        int cueIndex = actionEvents.size();
        GridPoint origin = BoardGeometry.cellFor(piece);
        EffectMovement movement = moveByEffect(piece, correct ? steps : -steps,
                correct ? "Correct answer." : "Incorrect answer.");
        actionEvents.add(cueIndex, new GameplayEvent.Cue(correct ? CORRECT : INCORRECT, origin,
                correct ? "Correct answer!" : "Incorrect answer!",
                new RoyalOutcome(correct ? RoyalOutcome.Kind.CORRECT : RoyalOutcome.Kind.INCORRECT,
                        movement.steps()), piece.getOwner()));
        finishMoveIfResolved();

        notifyObservers();

        return ActionResult.OK;
    }

    private void applySurprise(Piece piece, SurpriseEffect effect) {
        Player recipient = piece.getOwner();
        String name = recipient.getName();
        GridPoint square = BoardGeometry.cellFor(piece);
        switch (effect) {
            case FINAL_HOME -> {
                moveMessage = "Surprise! " + name + " sent a piece to final home.";
                royalSurprise(SURPRISE_POSITIVE, square, RoyalOutcome.Kind.FINAL_HOME, recipient);
                GridPoint home = boardGeometry.routeCell(recipient.getColor(), piece.maxProgress());
                placeAndCapture(piece, piece.maxProgress(), TELEPORT, List.of(square, home));
            }
            case MOVE_OPPONENT_BACK -> {
                surpriseTargets = players.stream()
                        .filter(player -> player != recipient)
                        .flatMap(player -> player.getPieces().stream())
                        .filter(target -> target.getProgress() > 0 && !target.isFinished())
                        .toList();
                surpriseChooser = surpriseTargets.isEmpty() ? null : recipient;
                moveMessage = surpriseTargets.isEmpty() ? "Surprise! No opponent piece can retreat."
                        : "Surprise! " + name + ", choose a highlighted opponent piece.";
                royalSurprise(SURPRISE_POSITIVE, square, surpriseTargets.isEmpty()
                        ? RoyalOutcome.Kind.NO_OPPONENT : RoyalOutcome.Kind.CHOOSE_OPPONENT, recipient);
            }
            case RETURN_TO_CASTLE -> {
                moveMessage = "Surprise! " + name + " sent a piece back to its castle.";
                royalSurprise(SURPRISE_NEGATIVE, square, RoyalOutcome.Kind.RETURN_TO_CASTLE, recipient);
                returnToCastle(piece, TELEPORT);
            }
            case MOVE_BACK_THREE -> {
                int cueIndex = actionEvents.size();
                EffectMovement movement = moveByEffect(piece, -3, "Surprise! " + name + ".");
                actionEvents.add(cueIndex, new GameplayEvent.Cue(SURPRISE_NEGATIVE, square, movement.message(),
                        new RoyalOutcome(RoyalOutcome.Kind.RETREAT, movement.steps()), recipient));
            }
            case SKIP_NEXT_TURN -> {
                skipNextTurn.add(recipient);
                moveMessage = "Surprise! " + name + " will skip their next turn.";
                royalSurprise(SURPRISE_NEGATIVE, square, RoyalOutcome.Kind.SKIP_TURN, recipient);
            }
            case EXTRA_ULTRABOOST -> {
                bonusRecipient = recipient;
                moveMessage = "Surprise! " + name + ", roll with Regular and UltraBoost.";
                royalSurprise(SURPRISE_POSITIVE, square, RoyalOutcome.Kind.EXTRA_ROLL, recipient);
            }
        }
    }

    private void royalSurprise(GameplayEvent.Type type, GridPoint square, RoyalOutcome.Kind kind, Player recipient) {
        actionEvents.add(new GameplayEvent.Cue(type, square, moveMessage, new RoyalOutcome(kind, 0), recipient));
    }

    private ActionResult moveSurpriseTarget(Piece piece) {
        if (piece == null || !surpriseTargets.contains(piece))
            return ActionResult.CHOOSE_OPPONENT_PIECE;
        int value = regularDie.roll();
        surpriseTargets = List.of();
        surpriseChooser = null;
        int cueIndex = actionEvents.size();
        GridPoint origin = BoardGeometry.cellFor(piece);
        EffectMovement movement = moveByEffect(piece, -((value + 1) / 2), "Surprise roll: " + value + ".");
        actionEvents.add(cueIndex, new GameplayEvent.Cue(SURPRISE_NEGATIVE, origin, movement.message(),
                new RoyalOutcome(RoyalOutcome.Kind.OPPONENT_RETREAT, movement.steps()), piece.getOwner()));
        finishMoveIfResolved();

        notifyObservers();

        return ActionResult.OK;
    }

    private record EffectMovement(String message, int steps) { }

    /** Effect movement follows the same landing rules as a dice move. */
    private EffectMovement moveByEffect(Piece piece, int steps, String message) {
        int start = piece.getProgress();
        MovementRules.Move move = MovementRules.evaluate(piece, 1, steps, opponentBlocks(piece.getOwner()));
        if (move == null) {
            moveMessage = movementMessage(message, 0);
            return new EffectMovement(moveMessage, 0);
        }
        placeOnRoute(piece, move);
        String outcome = movementMessage(message, move.destination() - start);
        moveMessage = outcome;
        resolveLanding(piece);
        return new EffectMovement(outcome, move.destination() - start);
    }

    private static String movementMessage(String message, int moved) {
        if (moved == 0)
            return message + " No legal movement.";
        return message + " " + (moved > 0 ? "Forward " : "Back ") + Math.abs(moved)
                + (Math.abs(moved) == 1 ? " step." : " steps.");
    }

    private void finishMoveIfResolved() {
        if (over || isMovePending())
            return;

        boolean keepsRoll = lastDiceRoll.regularValue() == 6 && !currentPlayer.isFinished();
        if (bonusRecipient != null) {
            if (currentPlayer != bonusRecipient) {
                if (keepsRoll)
                    suspendedRolls.push(new SuspendedRoll(currentPlayer, consecutiveSixes));
                currentPlayer = bonusRecipient;
                turnNumber++;
            }
            bonusRecipient = null;
            extraUltraBoostRoll = true;
        } else if (!keepsRoll) {
            advanceTurn();
        }
    }

    private void placeOnRoute(Piece piece, MovementRules.Move move) {
        placeAndCapture(piece, move.destination(), ROUTE, move.path(piece));
    }

    private void placeAndCapture(Piece piece, int destination, GameplayEvent.Travel travel, List<GridPoint> path) {
        PieceLocation previous = piece.getLocation();
        GridPoint origin = path.get(0);
        GridPoint landing = path.get(path.size() - 1);
        boolean wasBlocked = isSharedBlock(piece.getOwner(), origin);
        boolean alreadyBlocked = isSharedBlock(piece.getOwner(), landing);
        if (previous == PieceLocation.CASTLE)
            cue(CASTLE_EXIT, origin, "");
        piece.placeAtProgress(destination);
        actionEvents.add(new GameplayEvent.Motion(piece, travel, path));
        cue(LANDING, landing, "");
        if (wasBlocked && !isSharedBlock(piece.getOwner(), origin))
            cue(BLOCK_REMOVED, origin, "Double block removed!");
        if (!alreadyBlocked && isSharedBlock(piece.getOwner(), landing))
            cue(BLOCK_CREATED, landing, "Double block created!");
        if (piece.getLocation() == PieceLocation.TRACK && boardGeometry.isProtectedSquare(piece.getTrackIndex())) {
            cue(PROTECTED, landing, "Protected square!");
        }
        captureOpponent(piece);
        if (travel == ROUTE && previous != PieceLocation.HOME && piece.getLocation() == PieceLocation.HOME) {
            cue(HOME_ENTRY, boardGeometry.getHomeLane(piece.getOwner().getColor()).get(0), "");
        }
        if (piece.isFinished()) {
            long count = piece.getOwner().getPieces().stream().filter(Piece::isFinished).count();
            cue(FINAL_HOME, landing, "Piece reached home! " + count + " of " + Player.PIECE_COUNT + " pieces home.");
        }
        if (piece.isFinished() && piece.getOwner().isFinished()) {
            finishOrder.add(piece.getOwner());
            over = finishOrder.size() == players.size() - 1;
            cue(VICTORY, landing, piece.getOwner().getName() + " completed all four pieces!");
        }
    }

    private void returnToCastle(Piece piece, GameplayEvent.Travel travel) {
        GridPoint origin = BoardGeometry.cellFor(piece);
        boolean wasBlocked = isSharedBlock(piece.getOwner(), origin);
        piece.returnToCastle();
        actionEvents.add(new GameplayEvent.Motion(piece, travel, List.of(origin, BoardGeometry.cellFor(piece))));
        if (wasBlocked && !isSharedBlock(piece.getOwner(), origin))
            cue(BLOCK_REMOVED, origin, "Double block removed!");
    }

    private static boolean isSharedBlock(Player owner, GridPoint square) {
        return owner.getPieces().stream().filter(piece -> piece.getLocation() == PieceLocation.TRACK
                && square.equals(BoardGeometry.cellFor(piece))).limit(2).count() == 2;
    }

    private void cue(GameplayEvent.Type type, GridPoint square, String message) {
        actionEvents.add(new GameplayEvent.Cue(type, square, message));
    }

    private void captureOpponent(Piece moved) {
        if (moved.getLocation() != PieceLocation.TRACK
                || boardGeometry.isProtectedSquare(moved.getTrackIndex())) {
            return;
        }
        List<Piece> opponents = new ArrayList<>();
        for (Player player : players) {
            if (player == moved.getOwner())
                continue;
            for (Piece piece : player.getPieces()) {
                if (piece.getLocation() == PieceLocation.TRACK
                        && piece.getTrackIndex() == moved.getTrackIndex()) {
                    opponents.add(piece);
                }
            }
        }
        if (opponents.size() == 1) {
            returnToCastle(opponents.get(0), CAPTURE);
        }
    }

    public List<Piece> getLegalPieces() {
        if (!movePending) {
            return surpriseTargets;
        }
        return List.copyOf(legalMoves(lastDiceRoll).keySet());
    }

    /**
     * Routes known before the choice. Surprise retreats have a die roll still to
     * come.
     */
    public Map<Piece, List<GridPoint>> getLegalPaths() {
        if (!movePending)
            return Map.of();
        Map<Piece, List<GridPoint>> paths = new LinkedHashMap<>();
        legalMoves(lastDiceRoll).forEach((piece, move) -> paths.put(piece, move.path(piece)));
        return Map.copyOf(paths);
    }

    /** A chained surprise can belong to someone other than the original roller. */
    public Player getDecisionPlayer() {
        return surpriseChooser == null ? currentPlayer : surpriseChooser;
    }

    // A surprise retreat has targets but no known destination until its die is rolled.
    Map<Piece, MovementRules.Move> pendingMoves() {
        return movePending ? legalMoves(lastDiceRoll) : Map.of();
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
            if (player == mover)
                continue;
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
