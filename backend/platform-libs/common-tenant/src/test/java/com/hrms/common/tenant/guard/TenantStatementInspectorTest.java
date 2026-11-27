package com.hrms.common.tenant.guard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hrms.common.tenant.TenantContext;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TenantStatementInspectorTest {

    private TenantStatementInspector inspector;

    @BeforeEach
    void setUp() {
        TenantTableRegistry registry = new TenantTableRegistry();
        registry.registerAll(List.of("employee", "`Employment`"));
        inspector = new TenantStatementInspector(registry, GuardMode.ENFORCE);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                // Hibernate-generated shapes
                "select e1_0.id,e1_0.tenant_id,e1_0.name from employee e1_0 where e1_0.tenant_id=?",
                "select e1_0.id from employee e1_0 where e1_0.id=? and e1_0.tenant_id=?",
                "update employee set name=?,version=? where id=? and version=? and tenant_id=?",
                "delete from employee where id=? and tenant_id=?",
                "insert into employee (name,tenant_id,id) values (?,?,?)",
                // Reviewed native SQL
                "SELECT COUNT(*) FROM employee WHERE tenant_id = ?",
                "select * from employee e join employment m on m.tenant_id = e.tenant_id and m.employee_id = e.id"
                        + " where e.tenant_id in (?)",
                "SELECT * FROM `hrms_core_hr`.`employee` WHERE (tenant_id = UUID_TO_BIN(?))",
                // Non-tenant tables and non-DML pass untouched
                "select * from plan where code = ?",
                "select 1",
                "SELECT DATABASE()",
            })
    void allowsScopedOrUnrelatedSql(String sql) {
        assertThatCode(() -> inspector.inspect(sql)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "select count(*) from employee",
                "SELECT * FROM employee WHERE name = 'x'",
                "select e.tenant_id from employee e",
                "insert into employee (id, name) values (?, ?)",
                // writes too complex to rewrite safely
                "delete from employee where id in (select id from employee)",
                "update employee e join employment m on m.employee_id = e.id set e.name = ?",
                "delete from employee where name = ? order by id limit 1",
                "select * from plan p join Employment m on m.id = p.id",
                "select * from employee where name = 'my_tenant_id = 1'",
            })
    void rejectsUnscopedSqlOnTenantTables(String sql) {
        assertThatThrownBy(() -> inspector.inspect(sql))
                .isInstanceOf(TenantIsolationViolationException.class)
                .hasMessageContaining("missing tenant_id");
    }

    @Test
    void hibernateEntityWritesAreScopedToCurrentTenant() {
        UUID tenant = UUID.fromString("0193f2c4-0000-7000-8000-00000000000a");

        String update = TenantContext.getAs(
                tenant, () -> inspector.inspect("update employee set name=?,version=? where id=? and version=?"));
        String delete = TenantContext.getAs(tenant, () -> inspector.inspect("delete from employee where id=? or x=?"));

        assertThat(update)
                .isEqualTo("update employee set name=?,version=? where (id=? and version=?) and tenant_id = X'"
                        + hex(tenant) + "'");
        assertThat(delete)
                .as("OR is parenthesised so the tenant condition cannot be bypassed")
                .isEqualTo("delete from employee where (id=? or x=?) and tenant_id = X'" + hex(tenant) + "'");
    }

    @Test
    void bulkWriteWithoutWhereIsLimitedToTenant() {
        UUID tenant = UUID.fromString("0193f2c4-0000-7000-8000-00000000000b");

        String sql = TenantContext.getAs(tenant, () -> inspector.inspect("delete from employee"));

        assertThat(sql).isEqualTo("delete from employee where tenant_id = X'" + hex(tenant) + "'");
    }

    @Test
    void writeWithoutTenantContextMatchesNothing() {
        assertThat(inspector.inspect("delete from employee where id=?"))
                .endsWith("tenant_id = X'00000000000000000000000000000000'");
    }

    private static String hex(UUID id) {
        return id.toString().replace("-", "");
    }

    @Test
    void logModeDoesNotThrow() {
        TenantTableRegistry registry = new TenantTableRegistry();
        registry.register("employee");
        TenantStatementInspector logOnly = new TenantStatementInspector(registry, GuardMode.LOG);

        assertThat(logOnly.inspect("select * from employee")).isEqualTo("select * from employee");
    }

    @Test
    void explicitBypassIsAllowed() {
        String result = TenantGuard.unscoped("integrity job", () -> inspector.inspect("select count(*) from employee"));

        assertThat(result).isEqualTo("select count(*) from employee");
        assertThatThrownBy(() -> inspector.inspect("select count(*) from employee"))
                .as("bypass ends with the block")
                .isInstanceOf(TenantIsolationViolationException.class);
    }

    @Test
    void emptyRegistryChecksNothing() {
        TenantStatementInspector fresh = new TenantStatementInspector(new TenantTableRegistry(), GuardMode.ENFORCE);

        assertThatCode(() -> fresh.inspect("select * from anything")).doesNotThrowAnyException();
    }
}
