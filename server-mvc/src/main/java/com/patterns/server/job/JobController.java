package com.patterns.server.job;

import com.patterns.common.job.JobService;
import com.patterns.common.job.JobSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class JobController { // 모든 패턴이 공통으로 쓰는 작업 생성/조회/취소 API

    private final JobService jobService;

    @PostMapping("/api/jobs")
    public JobSnapshot create(@RequestParam(defaultValue = "10") int duration, @RequestParam(defaultValue = "-1") int failAt) {
        return jobService.submit(duration, failAt);
    }

    @GetMapping("/api/jobs")
    public List<JobSnapshot> list() {
        return jobService.findAll();
    }

    @GetMapping("/api/jobs/{id}")
    public JobSnapshot get(@PathVariable String id) {
        return jobService.find(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "job not found: " + id));
    }

    @PostMapping("/api/jobs/{id}/cancel")
    public JobSnapshot cancel(@PathVariable String id) {
        return jobService.cancel(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "job not found: " + id));
    }

}
