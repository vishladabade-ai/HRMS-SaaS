package com.hrms.common.tenant.guard;

import com.hrms.common.tenant.HibernateTenantResolver;
import com.hrms.common.tenant.TenantContext;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Defence in depth for MySQL, which has no row-level security (ADR 0001). Every SQL statement
 * Hibernate sends (generated or native) passes through here.
 *
 * <p>Rules for statements touching a tenant table:
 * <ul>
 *   <li>SELECT must contain {@code tenant_id =}, {@code tenant_id in} or {@code tenant_id <=>} in a
 *       WHERE/ON clause, otherwise it is rejected (ENFORCE) or logged (LOG).</li>
 *   <li>INSERT must list the {@code tenant_id} column.</li>
 *   <li>Single-table UPDATE / DELETE without a tenant predicate are <b>rewritten</b> to
 *       {@code ... WHERE (original) AND tenant_id = X'<current tenant>'}. Hibernate's own
 *       update/delete-by-id statements carry no tenant column, so this makes MySQL enforce the
 *       tenant on every write. Writes too complex to rewrite safely (subqueries, joins, ORDER BY,
 *       LIMIT, several WHERE clauses) are rejected instead.</li>
 *   <li>Statements on non-tenant tables pass untouched.</li>
 * </ul>
 * This is a guard against mistakes, not a SQL parser: it catches the realistic failure (a native
 * query or a new code path that forgot the tenant), while Hibernate's {@code @TenantId} is the
 * primary mechanism.
 */
public class TenantStatementInspector implements StatementInspector {

    private static final Logger log = LoggerFactory.getLogger(TenantStatementInspector.class);

    private static final Pattern TABLE_REF =
            Pattern.compile("\\b(?:from|join|update|into)\\s+`?(?:[a-z0-9_]+`?\\.`?)?([a-z0-9_]+)`?");
    private static final Pattern TENANT_PREDICATE = Pattern.compile(
            "\\b(?:where|on|and|or|\\()\\s*(?:\\(\\s*)*(?:[a-z0-9_]+\\.)?`?tenant_id`?\\s*(?:=|<=>|in\\b)");
    private static final Pattern INSERT_COLUMNS = Pattern.compile("^\\s*insert\\s+into\\s+[^(]+\\(([^)]*)\\)");
    private static final Pattern WHERE = Pattern.compile("(?i)\\swhere\\s");
    private static final Pattern COMPLEX_WRITE =
            Pattern.compile("\\bselect\\b|\\bjoin\\b|\\border by\\b|\\blimit\\b|\\bunion\\b|;");

    private final TenantTableRegistry registry;
    private final GuardMode mode;

    public TenantStatementInspector(TenantTableRegistry registry, GuardMode mode) {
        this.registry = registry;
        this.mode = mode;
    }

    @Override
    public String inspect(String sql) {
        if (mode == GuardMode.OFF || sql == null || registry.isEmpty() || TenantGuard.isBypassed()) {
            return sql;
        }
        String normalized = sql.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        String verb = firstWord(normalized);
        if (!(verb.equals("select")
                || verb.equals("update")
                || verb.equals("delete")
                || verb.equals("insert")
                || verb.equals("with"))) {
            return sql;
        }
        String touched = firstTenantTable(normalized, registry.tables());
        if (touched == null) {
            return sql;
        }
        if (verb.equals("insert")) {
            if (!insertListsTenant(normalized)) {
                violation(touched, sql);
            }
            return sql;
        }
        if (hasTenantPredicate(normalized)) {
            return sql;
        }
        if (verb.equals("update") || verb.equals("delete")) {
            String rewritten = scopeWrite(sql, normalized);
            if (rewritten != null) {
                return rewritten;
            }
        }
        violation(touched, sql);
        return sql;
    }

    /** Adds the current tenant to a simple single-table write; null when the statement is not simple. */
    static String scopeWrite(String sql, String normalized) {
        if (COMPLEX_WRITE.matcher(normalized).find()) {
            return null;
        }
        String tenantClause = "tenant_id = " + tenantLiteral();
        Matcher where = WHERE.matcher(sql);
        if (!where.find()) {
            return sql.stripTrailing() + " where " + tenantClause;
        }
        int conditionStart = where.end();
        if (where.find()) {
            return null;
        }
        return sql.substring(0, conditionStart) + "("
                + sql.substring(conditionStart).strip() + ") and " + tenantClause;
    }

    /** MySQL hex literal of the current tenant (never user input, so no injection risk). */
    private static String tenantLiteral() {
        UUID tenant = TenantContext.current().orElse(HibernateTenantResolver.NO_TENANT);
        return "X'" + tenant.toString().replace("-", "") + "'";
    }

    static boolean hasTenantPredicate(String normalizedSql) {
        return TENANT_PREDICATE.matcher(normalizedSql).find();
    }

    static boolean insertListsTenant(String normalizedSql) {
        Matcher m = INSERT_COLUMNS.matcher(normalizedSql);
        return m.find() && m.group(1).replace("`", "").matches("(?:.*[ ,])?tenant_id(?:[ ,].*)?");
    }

    private static String firstTenantTable(String normalizedSql, Set<String> tenantTables) {
        Matcher m = TABLE_REF.matcher(normalizedSql);
        while (m.find()) {
            if (tenantTables.contains(m.group(1))) {
                return m.group(1);
            }
        }
        return null;
    }

    private void violation(String table, String sql) {
        String shortSql = sql.length() > 300 ? sql.substring(0, 300) + "…" : sql;
        String message = "Unscoped SQL on tenant table '" + table + "' (missing tenant_id predicate): " + shortSql;
        if (mode == GuardMode.ENFORCE) {
            throw new TenantIsolationViolationException(message);
        }
        log.error("TENANT_GUARD_VIOLATION {}", message);
    }

    private static String firstWord(String s) {
        int space = s.indexOf(' ');
        String word = space < 0 ? s : s.substring(0, space);
        return word.startsWith("(") ? word.substring(1) : word;
    }
}
