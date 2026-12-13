package io.orama.marketdata.universe;

import io.orama.marketdata.provider.ProviderRequestGuard;
import io.orama.marketdata.provider.UniverseProvider;
import io.orama.marketdata.provider.model.ProviderListing;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

@Service("universeService")
@Slf4j
public class UniverseSyncDispatcher {

    private final UniverseProperties props;
    private final UniverseProvider provider;
    private final ProviderRequestGuard requestGuard;
    private final UniverseListingReconciler listingReconciler;
    private final MarketClaimRepository claimRepository;
    private final UniverseLeaseHeartbeat heartbeats;
    private final Semaphore slots;
    private final ExecutorService executor;

    private volatile boolean stopping;


    public UniverseSyncDispatcher(
        UniverseProperties props,
        UniverseProvider provider,
        ProviderRequestGuard requestGuard,
        UniverseListingReconciler listingReconciler,
        MarketClaimRepository claimRepository,
        UniverseLeaseHeartbeat heartbeats
    ) {
        this.props = props;
        this.provider = provider;
        this.requestGuard = requestGuard;
        this.listingReconciler = listingReconciler;
        this.claimRepository = claimRepository;
        this.heartbeats = heartbeats;
        this.slots = new Semaphore(props.batchSize());
        executor = Executors.newFixedThreadPool(
            props.batchSize(),
            Thread.ofVirtual().name("universe-worker-", 0).factory()
        );
    }

    public void dispatch() {
        if (stopping || requestGuard.isCoolingDown(props.provider()))
            return;
        for (int i = 0; i < props.batchSize() && !stopping; i++) {
            if (!slots.tryAcquire())
                return;
            try {
                executor.execute(this::runWorker);
            } catch (RejectedExecutionException e) {
                slots.release();
                if (!stopping)
                    log.error("Universe worker submission rejected", e);
                return;
            }
        }
    }

    private void runWorker() {
        try {
            if (!stopping && !Thread.currentThread().isInterrupted()) {
                var claim = claimRepository.claimNext(props.provider(), props.leaseDuration());
                if (claim.isEmpty()) return;
                process(claim.get());
            }
        } catch (Exception e) {
            log.error("universe worker stopped unexpectedly", e);
        } finally {
            slots.release();
        }
    }

    public void process(MarketClaim claim) {
        try {
            Set<ProviderListing> listings;
            Set<ProviderListing> delisted;
            try (var heartbeat = heartbeats.start(claim)) {
                listings = requestGuard.fetch(props.provider(), () -> provider.fetchListings(claim.marketCode()));
                if (CollectionUtils.isEmpty(listings))
                    throw new IllegalStateException("Empty universe response for " + claim.marketCode());
                delisted = requestGuard.fetch(props.provider(), () -> provider.fetchDelistedListings(claim.marketCode()));
                heartbeat.finishFetch();
            }

            listingReconciler.reconcile(claim, listings, delisted);
            log.info("Universe synchronized: market={} fetched={} claim={}", claim.marketCode(), listings.size(), claim.claimVersion());

        } catch (StaleMarketClaimException e) {
            log.warn("Discarding expired or superseded claim: market={} version={}", claim.marketCode(), claim.claimVersion(), e);
        } catch (RuntimeException e) {
            log.error("Universe synchronization failed market={} version={}", claim.marketCode(), claim.claimVersion(), e);
            scheduleRetry(claim, ProviderRequestGuard.retryDelay(e, props.retryDelay()));
        }
    }

    private void scheduleRetry(MarketClaim claim, Duration delay) {
        boolean interrupted = Thread.interrupted();
        try {
            if (!claimRepository.scheduleRetry(claim, delay))
                log.debug("Claim no longer current market={} version={}", claim.marketCode(), claim.claimVersion());
        } catch (RuntimeException e) {
            log.error("Retry scheduling failed; lease expiry permits recovery: market={}", claim.marketCode(), e);
        } finally {
            if (interrupted)
                Thread.currentThread().interrupt();
        }
    }

    @PreDestroy
    public void close() {
        stopping = true;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(30, TimeUnit.SECONDS))
                executor.shutdownNow();
        } catch (InterruptedException e) {
            log.error("Interrupted while waiting for termination", e);
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

}
