package com.patterns.receiver.api;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@RestController
@RequiredArgsConstructor
public class ReceiverController {

    private final AtomicInteger failNextCount = new AtomicInteger(0);
    private final Deque<ReceivedRequest> history = new ConcurrentLinkedDeque<>();

    private static final int MAX_HISTORY = 100;

    // Callback / Webhook 수신
    @PostMapping("/receiver/hooks/**")
    public ResponseEntity<Map<String, Object>> receive(
            HttpServletRequest request,
            @RequestHeader Map<String, String> headers,
            @RequestBody(required = false) String body
    ) {
        boolean fail = failNextCount.getAndUpdate(n -> n > 0 ? n - 1 : 0) > 0;
        int status = fail ? 500 : 200;

        ReceivedRequest received = new ReceivedRequest(
                Instant.now(),
                request.getRequestURI(),
                headers,
                body,
                status
        );

        history.addFirst(received);
        while (history.size() > MAX_HISTORY) {
            history.pollLast();
        }

        log.info("[{}] {} body={}", status, received.path(), body);

        return ResponseEntity.status(status)
                .body(Map.of("received", !fail, "status", status));
    }

    // 수신 이력 조회
    @GetMapping("/receiver/history")
    public List<ReceivedRequest> history() {
        return new ArrayList<>(history);
    }

    // 이력 초기화
    @DeleteMapping("/receiver/history")
    public ResponseEntity<Void> clear() {
        history.clear();

        return ResponseEntity.noContent().build();
    }

    // 다음 n번 요청을 500으로 응답(재 시도용)
    @PostMapping("/receiver/control/fail-next")
    public Map<String, Integer> failNext(@RequestParam(defaultValue = "1") int count) {
        failNextCount.set(count);

        return Map.of("failNext", count);
    }

}
