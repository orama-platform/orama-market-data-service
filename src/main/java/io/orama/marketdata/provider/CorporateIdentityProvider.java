package io.orama.marketdata.provider;

import io.orama.marketdata.provider.model.CorporateIdentity;

import java.util.Optional;

public interface CorporateIdentityProvider {
    Optional<CorporateIdentity> fetchCorporateIdentity(String isin);
}
