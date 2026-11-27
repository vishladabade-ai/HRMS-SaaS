package com.hrms.common.audit.testapp;

import com.hrms.common.audit.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A platform-level (non-tenant), hard-deletable entity, like plan or module. */
@Entity
@Table(name = "catalog_item")
public class CatalogItem extends AuditedEntity {

    @Column(nullable = false)
    private String code;

    protected CatalogItem() {}

    public CatalogItem(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
