package com.dics.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Micrometer emission points (master §11.2): broadcast latency, seq gaps,
 * replay-vs-resync, flush lag, lock wait, @Version retry, cursor drop/coalesce,
 * evictions by reason. NFR-02 (&lt;500ms) binds p95 ONLY and is verified by the
 * 100-WS-client load test ("should" phase) — never claimed from these meters alone.
 */
@Component
public class MetricsService {

    private final MeterRegistry registry;
    private final ConcurrentHashMap<String, Long> flushLagByDiagram = new ConcurrentHashMap<>();

    public MetricsService(MeterRegistry registry) {
        this.registry = registry;
        Gauge.builder("dics.flush.lag.ops", flushLagByDiagram,
                        map -> map.values().stream().mapToLong(Long::longValue).sum())
                .description("Sum over live diagrams of serverSeq - lastFlushedSeq")
                .register(registry);
        Counter.builder("dics.cursor.db_queries").description("DB queries from cursor handler (target 0)")
                .register(registry);
    }

    public Timer broadcastTimer() {
        return Timer.builder("dics.broadcast.latency").publishPercentiles(0.5, 0.95, 0.99)
                .description("End-to-end broadcast latency").register(registry);
    }

    public void recordBroadcast(long latencyMs) {
        broadcastTimer().record(latencyMs, TimeUnit.MILLISECONDS);
    }

    public void incSeqGap() {
        Counter.builder("dics.seq.gaps").register(registry).increment();
    }

    public void incReplay() {
        Counter.builder("dics.replay.count").register(registry).increment();
    }

    public void incResync() {
        Counter.builder("dics.resync.count").register(registry).increment();
    }

    public void incVersionRetry() {
        Counter.builder("dics.flush.version.retries").register(registry).increment();
    }

    public void incCursorDropped() {
        Counter.builder("dics.cursor.dropped").register(registry).increment();
    }

    public void incCursorCoalesced() {
        Counter.builder("dics.cursor.coalesced").register(registry).increment();
    }

    public void incCursorDbQuery() {
        registry.counter("dics.cursor.db_queries").increment();
    }

    public void incEviction(String reason) {
        Counter.builder("dics.evictions").tag("reason", reason != null ? reason : "unknown")
                .register(registry).increment();
    }

    public void setFlushLag(String diagramId, long lag) {
        flushLagByDiagram.put(diagramId, Math.max(0, lag));
    }

    public void clearFlushLag(String diagramId) {
        flushLagByDiagram.remove(diagramId);
    }
}
