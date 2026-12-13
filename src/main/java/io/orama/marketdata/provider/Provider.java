package io.orama.marketdata.provider;

import io.orama.marketdata.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import static io.orama.marketdata.common.validation.ValidationPatterns.PROVIDER_CODE;
import static io.orama.marketdata.common.validation.ValidationPatterns.PROVIDER_CODE_REGEX;
import static io.orama.marketdata.common.validation.DomainChecks.validRegex;
import static io.orama.marketdata.common.validation.DomainChecks.validText;

@Entity
@Table(
    name = "provider",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_provider_code",
        columnNames = "code"
    )
)
@Getter
public class Provider extends BaseEntity {

    @Column(name = "code", nullable = false, length = 32)
    @NotNull
    @Pattern(regexp = PROVIDER_CODE_REGEX)
    private String code;

    @Column(name = "name", nullable = false, length = 128)
    @Size(max = 128)
    @NotBlank
    private String name;

    protected Provider() {
    }

    public Provider(String code, String name) {
        this.code = validRegex(code, PROVIDER_CODE, "code");
        this.name = validText(name, "name", 128);
    }

}
