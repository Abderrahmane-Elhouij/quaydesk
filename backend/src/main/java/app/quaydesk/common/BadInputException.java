package app.quaydesk.common;

/** Input that cannot be processed at all, such as an unreadable upload (answered with 400). */
public class BadInputException extends RuntimeException {

    public BadInputException(String message) {
        super(message);
    }
}
