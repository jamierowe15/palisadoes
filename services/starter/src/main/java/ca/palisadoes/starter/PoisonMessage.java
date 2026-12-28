package ca.palisadoes.starter;

/** A message that will fail the same way every time. */
public class PoisonMessage extends RuntimeException {
    public PoisonMessage(String reason, Throwable cause) {
        super(reason, cause);
    }
}
