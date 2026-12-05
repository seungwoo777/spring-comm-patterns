package com.patterns.server.polling;

import com.patterns.common.job.JobService;
import com.patterns.common.job.JobSnapshot;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.DeferredResult;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * since(마지막으로 받은 version)보다 새 상태가 생길 때 까지 응답을 미룸.
 * 타임아웃이면 204 -> 클라이언트는 즉시 재요청
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class LongPollingController {

    private final JobService jobService;
    private final LongPollingRegistry registry;

    private static final long MAX_TIMEOUT_SEC = 55;

    // DeferredResult 방식 -> 대기 중 Tomcat 스레드 반환
    // DeferredResult: Spring MVC에서 요청을 받은 스레드를 바로 반환해 스레드 블로킹을 피하고 다른 스레드나 이벤트가 결과를 넣어줄 때 응답을 보내는 비동기 처리 클래스
    @GetMapping("/api/polling/long/jobs/{id}")
    public DeferredResult<ResponseEntity<JobSnapshot>> poll(
            @PathVariable String id,
            @RequestParam(defaultValue = "-1") long since,
            @RequestParam(defaultValue = "30") long timeoutSec
    ) {
        long timeoutMs = Math.clamp(timeoutSec, 1L, MAX_TIMEOUT_SEC) * 1000;

        DeferredResult<ResponseEntity<JobSnapshot>> deferred = new DeferredResult<>(timeoutMs);

        Optional<JobSnapshot> current = jobService.find(id);
        if(current.isEmpty()) {
            deferred.setResult(ResponseEntity.notFound().build());

            return deferred;
        }

        if(isReady(current.get(), since)) {
            deferred.setResult(ResponseEntity.ok(current.get()));

            return deferred;
        }

        CompletableFuture<JobSnapshot> future = registry.await(id, since);
        future.thenAccept(snapshot -> deferred.setResult(ResponseEntity.ok(snapshot)));

        deferred.onTimeout(() ->
            deferred.setResult(ResponseEntity.noContent().build())
        );

        // 응답 완료, 연결 끊김 시 대기자 정리
        deferred.onCompletion(() ->
                future.cancel(false)
        );

        deferred.onError(e ->
                future.cancel(false)
        );

        // lost update 방지(조회 ~ 등록 사이에 상태가 바뀌었을 수 있으므로 한번 더 확인)
        jobService.find(id)
                .filter(snapshot -> isReady(snapshot, since))
                .ifPresent(future::complete);

        log.debug("[long-polling] deferred wait id={} since={} thread={}", id, since, Thread.currentThread().getName());

        return deferred; // 여기서 Tomcat 스레드는 즉시 반환
    }

    // Blocking 방식(Future.get()) -> 대기 내내 Tomcat 스레드 점유

    @GetMapping("/api/polling/long/jobs/{id}/blocking")
    public ResponseEntity<JobSnapshot> pollBlocking(
            @PathVariable String id,
            @RequestParam(defaultValue = "-1") long since,
            @RequestParam(defaultValue = "30") long timeoutSec
    ) throws InterruptedException {
        long timeout = Math.clamp(timeoutSec, 1L, MAX_TIMEOUT_SEC);

        Optional<JobSnapshot> current = jobService.find(id);
        if (current.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        if (isReady(current.get(), since)) {
            return ResponseEntity.ok(current.get());
        }

        CompletableFuture<JobSnapshot> future = registry.await(id, since);

        try {
            jobService.find(id)
                    .filter(snapshot -> isReady(snapshot, since))
                    .ifPresent(future::complete);

            log.debug("[long-polling] blocking wait id={} since={} thread={}", id, since, Thread.currentThread().getName());

            return ResponseEntity.ok(future.get(timeout, TimeUnit.SECONDS));
        }
        catch (TimeoutException e) {
            return ResponseEntity.noContent()
                    .build();
        }
        catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        }
        finally {
            future.cancel(false);
        }
    }
    // 현재 대기 중인 Long Poll 요청 수

    @GetMapping("/api/polling/long/wating")
    public Map<String, Integer> waiting() {
        return Map.of("waiting", registry.waitingCount());
    }

    private boolean isReady(JobSnapshot snapshot, long since) {
        return snapshot.version() > since || snapshot.isTerminal();
    }

}
