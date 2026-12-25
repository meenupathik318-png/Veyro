package in.veyro.core;

/** Something that isn't allowed. The message is shown and spoken as it is. */
public final class Refused extends RuntimeException {
    public Refused(String message) { super(message); }
}
