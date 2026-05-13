package io.orama.marketdata.data;

import io.orama.marketdata.data.dto.CorporateIdentityDto;

import java.util.Optional;

public interface CorporateIdentityProvider {
    Optional<CorporateIdentityDto> fetchCorporateIdentity(String isin);
}
