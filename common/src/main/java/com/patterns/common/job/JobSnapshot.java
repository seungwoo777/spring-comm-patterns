package com.patterns.common.job;

import java.time.Instant;

// Job의 특정 시점 상태 - version은 상태가 바뀔 때마다 1씩 증가 -> Long Polling의 since 기준값 사용
public record JobSnapshot(
        String id,
        JobStatus status,
        int progress,
        String result,
        String error,
        long version,
        Instant createdAt,
        Instant updatedAt
) {
    public boolean isTerminal() {
        return status.isTerminal();
    }
}
