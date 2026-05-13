package io.orama.marketdata.common.concurrent;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LeaseHeartBeatTest {

    @Test
    void failedRenewalInterruptsFetchAndPreventsFinalRenewal()
        throws InterruptedException, ExecutionException, TimeoutException {
        var renewalFailure = new IllegalStateException("Lease renewal failed");
        var renewalAttempts = new AtomicInteger();
        var pendingProviderResponse = new CompletableFuture<Void>();

        try (var heartbeat = new LeaseHeartBeat(1, "test-heartbeat-", Duration.ofMillis(10), Duration.ofSeconds(30));
             var worker = Executors.newSingleThreadExecutor(Thread.ofVirtual().factory())) {
            var fetch = worker.submit(() -> {
                try (var handle = heartbeat.start("test fetch", () -> {
                    renewalAttempts.incrementAndGet();
                    throw renewalFailure;
                })) {
                    assertThatExceptionOfType(InterruptedException.class)
                        .isThrownBy(() -> pendingProviderResponse.get(5, SECONDS));
                    assertThatThrownBy(handle::finishFetch).isSameAs(renewalFailure);
                }
            });

            fetch.get(10, SECONDS);
            assertThat(renewalAttempts).hasValue(1);
        }
    }
}
