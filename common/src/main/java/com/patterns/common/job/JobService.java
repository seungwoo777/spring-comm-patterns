package com.patterns.common.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// duration을 흉내내는 실행 - 1초마다 진행률을 올리고 상태가 바뀔때 마다 JobChangeEvent 발행
@Slf4j
@Service
@RequiredArgsConstructor
public class JobService implements DisposableBean {

    private final ApplicationEventPublisher publisher;
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final Map<String, Thread> runningThreads = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    /**
     * @param durationSeconds 작업 시간(초), 1~300
     * @param failAtPercent 이 진행률에 도달하면 실패시킴 -1이면 실패 없음
     */
    public JobSnapshot submit(int durationSeconds, int failAtPercent) {
        int duration = Math.clamp(durationSeconds, 1, 300);

        Job job = new Job(UUID.randomUUID().toString().substring(0, 8));
        jobs.put(job.getId(), job);

        JobSnapshot created = job.snapshot();
        publish(created);

        executor.submit(() -> run(job, duration, failAtPercent));

        log.info("[job] submitted id={} duration={}s failAt={}", job.getId(), duration, failAtPercent);

        return created;
    }

    public Optional<JobSnapshot> find(String id) {
        return Optional.ofNullable(jobs.get(id))
                .map(Job::snapshot);
    }

    public List<JobSnapshot> findAll() {
        return jobs.values().stream()
                .map(Job::snapshot)
                .sorted(Comparator.comparing(JobSnapshot::createdAt).reversed())
                .toList();
    }

    public Optional<JobSnapshot> cancel(String id) {
        Job job = jobs.get(id);
        if (job == null) {
            return Optional.empty();
        }

        Thread thread = runningThreads.get(id);
        if (thread != null) {
            thread.interrupt(); // run()의 InterruptedException 경로에서 CANCELLED 처리
        }
        else {
            publish(job.cancel()); // 아직 시작 전이면 바로 취소
        }

        return Optional.of(job.snapshot());
    }

    private void run(Job job, int duration, int failAtPercent) {
        runningThreads.put(job.getId(), Thread.currentThread());

        try {
            JobSnapshot started = job.start();
            if (started == null) {
                return; // 시작 전에 취소됨
            }

            publish(started);

            for (int sec = 1; sec <= duration; sec++) {
                Thread.sleep(1000);

                int progress = sec * 100 / duration;

                if (failAtPercent >= 0 && progress >= failAtPercent) {
                    throw new IllegalStateException("simulated failure at " + progress + "%");
                }

                if (sec < duration) {
                    publish(job.progress(progress));
                }
            }

            publish(job.complete("result-of-" + job.getId()));

        }
        catch (InterruptedException e) {
            publish(job.cancel());
            Thread.currentThread().interrupt();
        }
        catch (Exception e) {
            publish(job.fail(e.getMessage()));
        }
        finally {
            runningThreads.remove(job.getId());
        }
    }

    private void publish(JobSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }

        log.debug("[job] {} {} {}% v{}", snapshot.id(), snapshot.status(), snapshot.progress(), snapshot.version());

        publisher.publishEvent(new JobChangedEvent(snapshot));
    }

    @Override
    public void destroy() {
        executor.shutdownNow();
    }

}
