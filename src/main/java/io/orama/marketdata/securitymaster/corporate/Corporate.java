package io.orama.marketdata.securitymaster.corporate;

import io.orama.marketdata.classification.Industry;
import io.orama.marketdata.common.persistence.Auditable;
import io.orama.marketdata.country.Country;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import static io.orama.marketdata.common.validation.ValidationPatterns.CIK;
import static io.orama.marketdata.common.validation.ValidationPatterns.CIK_REGEX;
import static io.orama.marketdata.common.validation.ValidationPatterns.LEI;
import static io.orama.marketdata.common.validation.ValidationPatterns.LEI_REGEX;
import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.validRegex;
import static io.orama.marketdata.common.validation.DomainChecks.validText;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(
    name = "corporate",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_corporate_lei", columnNames = "lei"),
        @UniqueConstraint(name = "uk_corporate_cik", columnNames = "cik")
    }
)
@Getter
public class Corporate extends Auditable {

    public static final int CORPORATE_NAME_LENGTH = 256;

    @Column(name = "name", nullable = false, length = CORPORATE_NAME_LENGTH)
    @NotBlank
    @Size(max = CORPORATE_NAME_LENGTH)
    private String name;

    @Column(name = "lei", length = 20)
    @Pattern(regexp = LEI_REGEX)
    private String lei;

    @Column(name = "cik", length = 10)
    @Pattern(regexp = CIK_REGEX)
    private String cik;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(
        name = "country_code",
        referencedColumnName = "iso_code_2"
    )
    private Country country;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "industry_id")
    private Industry industry;

    protected Corporate() {
    }

    private Corporate(String name) {
        updateName(name);
    }

    public static Corporate identifiedByLeiAndCik(String name, String lei, String cik) {
        Corporate corporate = new Corporate(name);
        corporate.assignLei(lei);
        corporate.assignCik(cik);
        return corporate;
    }

    public static Corporate identifiedByLei(String name, String lei) {
        Corporate corporate = new Corporate(name);
        corporate.assignLei(lei);
        return corporate;
    }

    public static Corporate identifiedByCik(String name, String cik) {
        Corporate corporate = new Corporate(name);
        corporate.assignCik(cik);
        return corporate;
    }

    public void assignLei(String lei) {
        if (this.lei != null)
            throw new IllegalStateException("lei is already assigned");
        this.lei = validRegex(lei, LEI, "lei");
    }

    public void assignCik(String cik) {
        if (this.cik != null)
            throw new IllegalStateException("cik is already assigned");
        this.cik = validRegex(cik, CIK, "cik");
    }

    public void updateName(String name) {
        this.name = validText(name, "name", CORPORATE_NAME_LENGTH);
    }

    public void updateCountry(Country country) {
        this.country = nonNull(country, "country");
    }

    public void updateIndustry(Industry industry) {
        this.industry = nonNull(industry, "industry");
    }

}
