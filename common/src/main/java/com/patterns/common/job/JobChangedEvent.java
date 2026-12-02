package com.patterns.common.job;

// Job 상태 변경 이벤트. 모든 통신 패턴(Polling, WebSocket, Webhook 등)이 이 이벤트를 구독
public record JobChangedEvent(JobSnapshot snapshot) {
}
