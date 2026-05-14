package io.orama.marketdata.common.persistence;

import lombok.experimental.UtilityClass;
import org.hibernate.proxy.HibernateProxy;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

@UtilityClass
public class EntityUtils {

    @SuppressWarnings("unchecked")
    public static <E, I> I getId(
        E entity,
        Function<E, I> function
    ) {
        Objects.requireNonNull(entity, "entity must not be null");
        Objects.requireNonNull(function, "function must not be null");

        return (entity instanceof HibernateProxy proxy)
            ? (I) proxy.getHibernateLazyInitializer().getIdentifier()
            : function.apply(entity);
    }

    public static <E> Class<?> getPersistenceClass(E entity) {
        return (entity instanceof HibernateProxy proxy)
            ? proxy.getHibernateLazyInitializer().getPersistentClass()
            : entity.getClass();
    }

    public static void updateIfPresent(BigDecimal value, Consumer<BigDecimal> updated) {
        if (value != null)
            updated.accept(value);
    }

}
