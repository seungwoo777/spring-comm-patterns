package com.patterns.server.polling;

import com.patterns.common.job.JobService;
import com.patterns.common.job.JobSnapshot;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@RestController
@RequiredArgsConstructor
public class ShortPollingController {

    private final JobService jobService;
    private final Map<String, AtomicLong> pollCounts = new ConcurrentHashMap<>();

    // 서버는 지금 상태를 즉시 응답 할 뿐 아무것도 기다리지 않음 - 변화가 없어도 클라이언트는 계속 요청 -> X-Poll-Count로 요청 수 확인
    @GetMapping("/api/polling/short/jobs/{id}")
    public ResponseEntity<JobSnapshot> poll(@PathVariable String id) {
        return jobService.find(id)
                .map(snapshot -> {
                    long count = pollCounts.computeIfAbsent(id, k -> new AtomicLong())
                            .incrementAndGet();

                    log.debug("[short-polling] poll #{} id={} {} {}% v{}", count, id, snapshot.status(), snapshot.progress(), snapshot.version());

                    return ResponseEntity.ok()
                            .header("X-Poll-Count", String.valueOf(count))
                            .body(snapshot);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

}
