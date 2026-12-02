package com.patterns.common.job;

public enum JobStatus {

    PENDING,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED
    ;

    public boolean isTerminal() {
        return this == COMPLETED || this == FAILED || this == CANCELLED;
    }

}
