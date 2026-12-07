package app.quaydesk.common;

/** A valid request that the current state of the data does not allow (answered with 409). */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
