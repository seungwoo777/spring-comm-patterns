package com.patterns.common.job;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.Instant;

// 내부 가변 외부에는 JobSnapshot만 노출 - 상태 변경 메소드는 변경이 일어났으면 새 스냅샷을 / 이미 종료된 Job이면 null 반환
@Getter
@RequiredArgsConstructor
final class Job {

    private final String id;
    private final Instant createdAt;

    private JobStatus status = JobStatus.PENDING;
    private int progress;
    private String result;
    private String error;
    private long version;
    private Instant updatedAt;

    Job(String id) {
        this.id = id;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    synchronized boolean isTerminal() {
        return status.isTerminal();
    }

    synchronized JobSnapshot snapshot() {
        return new JobSnapshot(
                id,
                status,
                progress,
                result,
                error,
                version,
                createdAt,
                updatedAt
        );
    }

    synchronized JobSnapshot start() {
        if (status != JobStatus.PENDING) {
            return null;
        }

        status = JobStatus.RUNNING;

        return touch();
    }

    synchronized JobSnapshot progress(int value) {
        if (status != JobStatus.RUNNING) {
            return null;
        }

        progress = value;

        return touch();
    }

    synchronized JobSnapshot complete(String value) {
        if (status.isTerminal()) {
            return null;
        }

        status = JobStatus.COMPLETED;
        progress = 100;
        result = value;

        return touch();
    }

    synchronized JobSnapshot fail(String message) {
        if (status.isTerminal()) {
            return null;
        }

        status = JobStatus.FAILED;
        error = message;

        return touch();
    }

    synchronized JobSnapshot cancel() {
        if (status.isTerminal()) {
            return null;
        }

        status = JobStatus.CANCELLED;

        return touch();
    }

    private JobSnapshot touch() {
        version++;
        updatedAt = Instant.now();

        return snapshot();
    }

}
