package Model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Immutable board geometry and piece routes for one match. */
public final class BoardGeometry {

    public static final int GRID_SIZE = 15;
    public static final int YARD_SIZE = 6;

    private static final List<GridPoint> TRACK = List.of(
            new GridPoint(6, 13), new GridPoint(6, 12), new GridPoint(6, 11), new GridPoint(6, 10), new GridPoint(6, 9),
            new GridPoint(5, 8), new GridPoint(4, 8), new GridPoint(3, 8), new GridPoint(2, 8), new GridPoint(1, 8), new GridPoint(0, 8),
            new GridPoint(0, 7), new GridPoint(0, 6),
            new GridPoint(1, 6), new GridPoint(2, 6), new GridPoint(3, 6), new GridPoint(4, 6), new GridPoint(5, 6),
            new GridPoint(6, 5), new GridPoint(6, 4), new GridPoint(6, 3), new GridPoint(6, 2), new GridPoint(6, 1), new GridPoint(6, 0),
            new GridPoint(7, 0), new GridPoint(8, 0),
            new GridPoint(8, 1), new GridPoint(8, 2), new GridPoint(8, 3), new GridPoint(8, 4), new GridPoint(8, 5),
            new GridPoint(9, 6), new GridPoint(10, 6), new GridPoint(11, 6), new GridPoint(12, 6), new GridPoint(13, 6), new GridPoint(14, 6),
            new GridPoint(14, 7), new GridPoint(14, 8),
            new GridPoint(13, 8), new GridPoint(12, 8), new GridPoint(11, 8), new GridPoint(10, 8), new GridPoint(9, 8),
            new GridPoint(8, 9), new GridPoint(8, 10), new GridPoint(8, 11), new GridPoint(8, 12), new GridPoint(8, 13), new GridPoint(8, 14),
            new GridPoint(7, 14), new GridPoint(6, 14)
    );

    private static final Map<PlayerColor, List<GridPoint>> HOME_LANES = Map.of(
            PlayerColor.RED, List.of(
                    new GridPoint(7, 13), new GridPoint(7, 12), new GridPoint(7, 11),
                    new GridPoint(7, 10), new GridPoint(7, 9), new GridPoint(7, 8)),
            PlayerColor.GREEN, List.of(
                    new GridPoint(1, 7), new GridPoint(2, 7), new GridPoint(3, 7),
                    new GridPoint(4, 7), new GridPoint(5, 7), new GridPoint(6, 7)),
            PlayerColor.YELLOW, List.of(
                    new GridPoint(7, 1), new GridPoint(7, 2), new GridPoint(7, 3),
                    new GridPoint(7, 4), new GridPoint(7, 5), new GridPoint(7, 6)),
            PlayerColor.BLUE, List.of(
                    new GridPoint(13, 7), new GridPoint(12, 7), new GridPoint(11, 7),
                    new GridPoint(10, 7), new GridPoint(9, 7), new GridPoint(8, 7))
    );

    private static final Map<PlayerColor, List<GridPoint>> CASTLE_SLOTS = Map.of(
            PlayerColor.RED, List.of(new GridPoint(1, 10), new GridPoint(4, 10), new GridPoint(1, 13), new GridPoint(4, 13)),
            PlayerColor.GREEN, List.of(new GridPoint(1, 1), new GridPoint(4, 1), new GridPoint(1, 4), new GridPoint(4, 4)),
            PlayerColor.YELLOW, List.of(new GridPoint(10, 1), new GridPoint(13, 1), new GridPoint(10, 4), new GridPoint(13, 4)),
            PlayerColor.BLUE, List.of(new GridPoint(10, 10), new GridPoint(13, 10), new GridPoint(10, 13), new GridPoint(13, 13))
    );

    private static final Map<PlayerColor, GridPoint> YARD_ORIGINS = Map.of(
            PlayerColor.GREEN, new GridPoint(0, 0),
            PlayerColor.YELLOW, new GridPoint(9, 0),
            PlayerColor.RED, new GridPoint(0, 9),
            PlayerColor.BLUE, new GridPoint(9, 9)
    );

    private static final BoardGeometry EASY_REFERENCE = createEasyReference();

    private final Difficulty difficulty;
    private final int gridSize;
    private final List<GridPoint> track;
    private final Map<PlayerColor, List<GridPoint>> homeLanes;
    private final Map<PlayerColor, List<GridPoint>> castleSlots;
    private final Map<PlayerColor, GridPoint> yardOrigins;
    private final Map<PlayerColor, List<Integer>> routes = new EnumMap<>(PlayerColor.class);
    private final Map<Integer, PlayerColor> starts = new HashMap<>();
    private final Map<Integer, Arrow> arrows = new HashMap<>();
    private final Map<Integer, SpecialSquare> specialSquares = new HashMap<>();

    BoardGeometry(Difficulty difficulty, int gridSize, List<List<GridPoint>> rings,
                          Map<PlayerColor, GridPoint> startCells, Map<PlayerColor, List<GridPoint>> arrowCells,
                          Map<PlayerColor, List<GridPoint>> homeLanes, Map<PlayerColor, List<GridPoint>> castleSlots,
                          Map<PlayerColor, GridPoint> yardOrigins) {
        this.difficulty = difficulty;
        this.gridSize = gridSize;
        this.track = rings.stream().flatMap(List::stream).toList();
        this.homeLanes = Map.copyOf(homeLanes);
        this.castleSlots = Map.copyOf(castleSlots);
        this.yardOrigins = Map.copyOf(yardOrigins);

        for (PlayerColor color : PlayerColor.values()) {
            GridPoint entry = startCells.get(color);
            starts.put(track.indexOf(entry), color);
            List<GridPoint> exits = arrowCells.get(color);
            GridPoint innerArrow = exits.get(exits.size() - 1);
            GridPoint firstHome = homeLanes.get(color).get(0);
            int dx = firstHome.column() - innerArrow.column();
            int dy = firstHome.row() - innerArrow.row();
            List<Integer> route = new ArrayList<>();
            int offset = 0;
            for (int ringIndex = 0; ringIndex < rings.size(); ringIndex++) {
                List<GridPoint> ring = rings.get(ringIndex);
                GridPoint exit = exits.get(ringIndex);
                int first = ring.indexOf(entry);
                int last = ring.indexOf(exit);
                if (first < 0 || last < 0) {
                    throw new IllegalArgumentException("Start or arrow does not connect to the track.");
                }
                int steps = Math.floorMod(last - first, ring.size());
                for (int step = 0; step <= steps; step++) {
                    route.add(offset + (first + step) % ring.size());
                }
                entry = new GridPoint(exit.column() + dx, exit.row() + dy);
                arrows.put(offset + last, new Arrow(color, entry));
                offset += ring.size();
            }
            routes.put(color, List.copyOf(route));
        }
    }

    static BoardGeometry forDifficulty(Difficulty difficulty, Random random) {
        return switch (difficulty) {
            case EASY -> {
                BoardGeometry board = createEasyLayout();
                board.placeSpecialSquares(random);
                yield board;
            }
            case MEDIUM -> new MediumBoardLayout().build(random);
            case HARD -> new HardBoardLayout().build(random);
        };
    }

    private static BoardGeometry createEasyLayout() {
        Map<PlayerColor, GridPoint> starts = new EnumMap<>(PlayerColor.class);
        Map<PlayerColor, List<GridPoint>> arrows = new EnumMap<>(PlayerColor.class);
        for (PlayerColor color : PlayerColor.values()) {
            starts.put(color, TRACK.get(color.getStartIndex()));
            arrows.put(color, List.of(TRACK.get(arrowIndex(color))));
        }
        return new BoardGeometry(Difficulty.EASY, GRID_SIZE, List.of(TRACK), starts, arrows,
                HOME_LANES, CASTLE_SLOTS, YARD_ORIGINS);
    }

    private static BoardGeometry createEasyReference() {
        BoardGeometry board = createEasyLayout();
        for (int index = 0; index < TRACK.size(); index++) {
            if (starColor(index) != null) {
                board.specialSquares.put(index, SpecialSquare.STAR);
            }
        }
        return board;
    }

    void placeSpecialSquares(Random random) {
        List<Integer> available = new ArrayList<>();

        for (int index = 0; index < track.size(); index++) {
            if (!starts.containsKey(index) && !arrows.containsKey(index)) {
                available.add(index);
            }
        }

        Collections.shuffle(available, random);

        int starCount = switch (difficulty) {
            case EASY -> 4;
            case MEDIUM -> 8;
            case HARD -> 12;
        };

        List<SpecialSquare> required = new ArrayList<>(
                Collections.nCopies(starCount, SpecialSquare.STAR));

        if (difficulty != Difficulty.EASY) {
            int countPerType = difficulty == Difficulty.HARD ? 3 : 2;
            for (SpecialSquare square : List.of(
                    SpecialSquare.EASY_QUESTION,
                    SpecialSquare.MEDIUM_QUESTION,
                    SpecialSquare.HARD_QUESTION,
                    SpecialSquare.SURPRISE)) {
                required.addAll(Collections.nCopies(countPerType, square));
            }
        }

        for (int i = 0; i < required.size(); i++) {
            specialSquares.put(available.get(i), required.get(i));
        }
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public int getGridSize() {
        return gridSize;
    }

    public List<GridPoint> getTrack() {
        return track;
    }

    public List<GridPoint> getHomeLane(PlayerColor color) {
        return homeLanes.get(color);
    }

    public List<GridPoint> getCastleSlots(PlayerColor color) {
        return castleSlots.get(color);
    }

    public GridPoint getYardOrigin(PlayerColor color) {
        return yardOrigins.get(color);
    }

    public PlayerColor getStartingColor(int trackIndex) {
        return starts.get(trackIndex);
    }

    public Arrow getArrow(int trackIndex) {
        return arrows.get(trackIndex);
    }

    public SpecialSquare getSpecialSquare(int trackIndex) {
        return specialSquares.get(trackIndex);
    }

    boolean isProtectedSquare(int trackIndex) {
        SpecialSquare square = getSpecialSquare(trackIndex);
        return square == SpecialSquare.STAR
                || square == SpecialSquare.SURPRISE
                || starts.containsKey(trackIndex);
    }

    int getTrackIndex(PlayerColor color, int progress) {
        return routes.get(color).get(progress);
    }

    int getHomeEntryProgress(PlayerColor color) {
        return routes.get(color).size();
    }

    int getMaxProgress(PlayerColor color) {
        return getHomeEntryProgress(color) + getHomeLane(color).size() - 1;
    }

    public record Arrow(PlayerColor color, GridPoint destination) { }

    public enum SpecialSquare {
        STAR, EASY_QUESTION, MEDIUM_QUESTION, HARD_QUESTION, SURPRISE
    }

    // Static accessors describe the fixed Easy reference layout used outside matches.
    public static BoardGeometry easy() {
        return EASY_REFERENCE;
    }

    public static List<GridPoint> track() {
        return TRACK;
    }

    public static List<GridPoint> homeLane(PlayerColor color) {
        return HOME_LANES.get(color);
    }

    public static List<GridPoint> castleSlots(PlayerColor color) {
        return CASTLE_SLOTS.get(color);
    }

    public static GridPoint yardOrigin(PlayerColor color) {
        return YARD_ORIGINS.get(color);
    }

    public static PlayerColor startingColor(int trackIndex) {
        for (PlayerColor color : PlayerColor.values()) {
            if (color.getStartIndex() == trackIndex) {
                return color;
            }
        }
        return null;
    }

    public static int arrowIndex(PlayerColor color) {
        return (color.getStartIndex() + Piece.HOME_ENTRY_PROGRESS - 1) % Piece.TRACK_LENGTH;
    }

    public static PlayerColor starColor(int trackIndex) {
        for (PlayerColor color : PlayerColor.values()) {
            if ((color.getStartIndex() + 8) % Piece.TRACK_LENGTH == trackIndex) {
                return color;
            }
        }
        return null;
    }

    /** Returns protection on the fixed Easy reference layout. */
    public static boolean isProtected(int trackIndex) {
        return EASY_REFERENCE.isProtectedSquare(trackIndex);
    }

    public static PlayerColor arrowColor(int trackIndex) {
        for (PlayerColor color : PlayerColor.values()) {
            if (arrowIndex(color) == trackIndex) {
                return color;
            }
        }
        return null;
    }

    public static GridPoint cellFor(Piece piece) {
        Player owner = piece.getOwner();
        BoardGeometry geometry = owner.getBoardGeometry();
        PlayerColor color = owner.getColor();
        return switch (piece.getLocation()) {
            case CASTLE -> geometry.getCastleSlots(color).get(piece.getIndex());
            case TRACK, HOME -> geometry.routeCell(color, piece.getProgress());
        };
    }

    GridPoint routeCell(PlayerColor color, int progress) {
        int homeEntry = getHomeEntryProgress(color);
        return progress < homeEntry
                ? track.get(getTrackIndex(color, progress))
                : getHomeLane(color).get(progress - homeEntry);
    }
}
