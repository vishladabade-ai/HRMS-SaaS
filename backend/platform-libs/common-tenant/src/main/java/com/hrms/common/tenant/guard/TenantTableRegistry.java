package com.hrms.common.tenant.guard;

import com.hrms.common.tenant.TenantScoped;
import jakarta.persistence.EntityManagerFactory;
import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.persister.entity.AbstractEntityPersister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Names of the tables that hold tenant data: every table mapped by a {@link TenantEntity}
 * subclass, plus any registered explicitly (e.g. join tables). Filled once the JPA metamodel exists.
 */
public class TenantTableRegistry {

    private static final Logger log = LoggerFactory.getLogger(TenantTableRegistry.class);

    private final Set<String> tables = ConcurrentHashMap.newKeySet();

    public void registerFrom(EntityManagerFactory emf) {
        SessionFactoryImplementor sf = emf.unwrap(SessionFactoryImplementor.class);
        sf.getMappingMetamodel().forEachEntityDescriptor(descriptor -> {
            if (TenantScoped.class.isAssignableFrom(descriptor.getMappedClass())
                    && descriptor instanceof AbstractEntityPersister persister) {
                register(persister.getTableName());
            }
        });
        log.info("Tenant guard protects tables: {}", tables);
    }

    public void register(String table) {
        tables.add(normalize(table));
    }

    public void registerAll(Collection<String> names) {
        names.forEach(this::register);
    }

    public Set<String> tables() {
        return Set.copyOf(tables);
    }

    public boolean isEmpty() {
        return tables.isEmpty();
    }

    /** "`hrms_core_hr`.`Employee`" → "employee". */
    static String normalize(String table) {
        String t = table.replace("`", "").replace("\"", "").trim().toLowerCase(Locale.ROOT);
        int dot = t.lastIndexOf('.');
        return dot >= 0 ? t.substring(dot + 1) : t;
    }
}
