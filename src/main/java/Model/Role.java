package Model;

public enum Role {
    PLAYER("Player"), ADMIN("Admin"), SUPER_ADMIN("Super Admin");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public boolean permits(Role required) {
        return compareTo(required) >= 0;
    }

    @Override
    public String toString() {
        return label;
    }
}
