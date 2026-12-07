package app.quaydesk.ticket;

public enum Channel {
    EMAIL("email"),
    PORTAL("the portal"),
    PHONE("phone"),
    CHAT("chat");

    private final String label;

    Channel(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
