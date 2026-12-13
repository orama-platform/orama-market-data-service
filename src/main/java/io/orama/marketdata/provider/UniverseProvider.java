package io.orama.marketdata.provider;

import io.orama.marketdata.provider.model.ProviderListing;

import java.util.Set;

public interface UniverseProvider {
    Set<ProviderListing> fetchListings(String marketCode);

    Set<ProviderListing> fetchDelistedListings(String marketCode);
}
