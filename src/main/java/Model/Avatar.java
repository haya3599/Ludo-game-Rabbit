package Model;

/** Portrait chosen independently of the player's board color. */
public enum Avatar {
    KING, PRINCESS, NINJA, WIZARD, PIRATE, COWBOY, GAMER, COOL;

    static Avatar defaultFor(PlayerColor color) {
        return color == null ? null : values()[color.ordinal()];
    }
}
