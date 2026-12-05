package com.patterns.server.polling;

import com.patterns.common.job.JobChangedEvent;
import com.patterns.common.job.JobSnapshot;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Long Polling 대기자 관리
 * 요칭이 오면 Future를 등록하고 JobChangedEvent가 오면 since보다 새 버전인 대기자를 깨움.
 */
@Component
public class LongPollingRegistry {

    private final Map<String, Set<Waiter>> waiters = new ConcurrentHashMap<>();

    public CompletableFuture<JobSnapshot> await(String jobId, long sinceVersion) {
        CompletableFuture<JobSnapshot> future = new CompletableFuture<>();

        Waiter waiter = new Waiter(sinceVersion, future);

        waiters.compute(jobId, (k, set) -> {
           Set<Waiter> target = (set != null) ? set : ConcurrentHashMap.newKeySet();
           target.add(waiter);

           return target;
        });

        // 완료, 취소, 타임아웃 어떤 경우든 등록 해제
        future.whenComplete((r,e) -> remove(jobId, waiter));

        return future;
    }

    public int waitingCount() {
        return waiters.values().stream()
                .mapToInt(Set::size)
                .sum();
    }

    @EventListener
    public void onChanged(JobChangedEvent event) {
        JobSnapshot snapshot = event.snapshot();

        Set<Waiter> set = waiters.get(snapshot.id());
        if(set == null) {
            return;
        }

        for (Waiter waiter: set) {
            if (snapshot.version() > waiter.sinceVersion() || snapshot.isTerminal()) {
                waiter.future().complete(snapshot);
            }
        }
    }

    private void remove(String jobId, Waiter waiter) {
        waiters.computeIfPresent(jobId, (k, set) -> {
           set.remove(waiter);

           return set.isEmpty() ? null : set;
        });
    }

}
