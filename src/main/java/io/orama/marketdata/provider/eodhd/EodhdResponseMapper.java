package io.orama.marketdata.provider.eodhd;

import io.orama.marketdata.provider.model.CorporateIdentity;
import io.orama.marketdata.provider.model.ProviderListing;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

@UtilityClass
public class EodhdResponseMapper {

    public static ProviderListing toUniverseListing(EodhdListing listing) {
        return new ProviderListing(
            listing.code(),
            listing.isin(),
            listing.exchange(),
            listing.currency()
        );
    }

    public static Optional<CorporateIdentity> toCorporateIdentity(EodhdIdMapping idMapping) {
        if (idMapping == null || CollectionUtils.isEmpty(idMapping.data()))
            return Optional.empty();

        var data = idMapping.data();
        String lei = uniqueIdentifier(data, EodhdIdMapping.IdMapping::lei);
        String cik = uniqueIdentifier(data, EodhdIdMapping.IdMapping::cik);

        if (lei == null && cik == null) return Optional.empty();

        return Optional.of(new CorporateIdentity(lei, cik));
    }

    private static String uniqueIdentifier(List<EodhdIdMapping.IdMapping> mappings, Function<EodhdIdMapping.IdMapping, String> extractor) {
        var values = mappings.stream()
            .map(extractor)
            .filter(Objects::nonNull)
            .map(String::strip)
            .filter(StringUtils::isNotBlank)
            .distinct()
            .toList();

        if (values.size() > 1)
            throw new IllegalArgumentException("Conflicting corporate identifiers in EODHD response");

        return values.isEmpty() ? null : values.getFirst();
    }


}
