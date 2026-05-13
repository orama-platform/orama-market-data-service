package io.orama.marketdata.common.persistence;

import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import org.hibernate.proxy.HibernateProxy;

import static io.orama.marketdata.common.persistence.EntityUtils.getPersistenceClass;

@MappedSuperclass
@Getter
public class BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    protected BaseEntity() {
    }

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BaseEntity entity)) return false;
        if (getPersistenceClass(this) != getPersistenceClass(entity)) return false;
        Long identifier = identifierOf(this);
        return identifier != null && identifier.equals(identifierOf(entity));
    }

    private static Long identifierOf(BaseEntity entity) {
        return (entity instanceof HibernateProxy proxy)
            ? (Long) proxy.getHibernateLazyInitializer().getInternalIdentifier()
            : entity.id;
    }

    @Override
    public final int hashCode() {
        return BaseEntity.class.hashCode();
    }
}
