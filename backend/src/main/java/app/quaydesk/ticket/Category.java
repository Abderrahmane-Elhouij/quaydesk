package app.quaydesk.ticket;

public enum Category {
    ACCESS("Access & login"),
    BUG("Bug"),
    QUESTION("How-to question"),
    INTEGRATION("Integrations"),
    FEATURE_REQUEST("Feature request");

    private final String label;

    Category(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
