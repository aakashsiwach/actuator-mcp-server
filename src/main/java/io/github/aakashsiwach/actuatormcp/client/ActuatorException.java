package io.github.aakashsiwach.actuatormcp.client;

/**
 * A problem talking to a target, with a message written for the AI assistant
 * (and the human reading its answer) so it can explain what to fix.
 */
public class ActuatorException extends RuntimeException {

    public ActuatorException(String message) {
        super(message);
    }

    public ActuatorException(String message, Throwable cause) {
        super(message, cause);
    }
}
