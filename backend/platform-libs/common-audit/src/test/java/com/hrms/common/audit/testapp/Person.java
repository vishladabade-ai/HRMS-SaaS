package com.hrms.common.audit.testapp;

import com.hrms.common.audit.Sensitive;
import com.hrms.common.audit.SoftDeletable;
import com.hrms.common.audit.TenantAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.hibernate.annotations.SQLRestriction;

@Entity
@Table(name = "person")
@SoftDeletable
@SQLRestriction("deleted_at is null")
public class Person extends TenantAuditedEntity {

    @Column(nullable = false)
    private String name;

    private String email;

    @Sensitive
    private String pan;

    @Sensitive
    @Column(precision = 14, scale = 2)
    private BigDecimal salary;

    protected Person() {}

    public Person(String name, String email, String pan, BigDecimal salary) {
        this.name = name;
        this.email = email;
        this.pan = pan;
        this.salary = salary;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setPan(String pan) {
        this.pan = pan;
    }
}
