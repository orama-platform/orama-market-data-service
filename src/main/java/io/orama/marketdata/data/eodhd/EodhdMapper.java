package io.orama.marketdata.data.eodhd;

import io.orama.marketdata.data.dto.CorporateIdentityDto;
import io.orama.marketdata.data.dto.UniverseListingDto;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

@UtilityClass
public class EodhdMapper {

    public static UniverseListingDto toUniverseListing(EodhdListing listing) {
        return new UniverseListingDto(
            listing.code(),
            listing.isin(),
            listing.exchange(),
            listing.currency()
        );
    }

    public static Optional<CorporateIdentityDto> toCorporateIdentity(EodhdIdMapping idMapping) {
        if (idMapping == null || CollectionUtils.isEmpty(idMapping.data()))
            return Optional.empty();

        var data = idMapping.data();
        String lei = uniqueIdentifier(data, EodhdIdMapping.IdMapping::lei);
        String cik = uniqueIdentifier(data, EodhdIdMapping.IdMapping::cik);

        if (lei == null && cik == null) return Optional.empty();

        return Optional.of(new CorporateIdentityDto(lei, cik));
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
            throw new IllegalArgumentException("Conflicting corporate identifiers: %s, found on %s".formatted(values, mappings));

        return values.isEmpty() ? null : values.getFirst();
    }


}
