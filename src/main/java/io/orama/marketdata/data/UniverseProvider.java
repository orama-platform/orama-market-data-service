package io.orama.marketdata.data;

import io.orama.marketdata.data.dto.UniverseListingDto;

import java.util.Set;

public interface UniverseProvider {
    Set<UniverseListingDto> fetchListings(String marketCode);

    Set<UniverseListingDto> fetchDelistedListings(String marketCode);
}
