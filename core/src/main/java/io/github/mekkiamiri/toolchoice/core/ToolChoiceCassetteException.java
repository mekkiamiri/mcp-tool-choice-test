package io.github.mekkiamiri.toolchoice.core;

import java.util.List;

public class ToolChoiceCassetteException extends AssertionError {

    public enum Code {
        MISSING_RECORDING,
        STALE_CASSETTE,
        PROMPT_CHANGED,
        NOT_ENOUGH_TRIALS
    }

    private final Code code;
    private final String caseId;
    private final List<String> changes;

    public ToolChoiceCassetteException(Code code, String caseId, List<String> changes, String message) {
        super("[" + code + "] " + message);
        this.code = code;
        this.caseId = caseId;
        this.changes = List.copyOf(changes);
    }

    public Code code() {
        return code;
    }

    public String caseId() {
        return caseId;
    }

    public List<String> changes() {
        return changes;
    }
}
