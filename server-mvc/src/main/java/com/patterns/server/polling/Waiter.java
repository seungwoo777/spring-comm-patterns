package com.patterns.server.polling;

import com.patterns.common.job.JobSnapshot;

import java.util.concurrent.CompletableFuture;

public record Waiter(long sinceVersion, CompletableFuture<JobSnapshot> future) {
}
