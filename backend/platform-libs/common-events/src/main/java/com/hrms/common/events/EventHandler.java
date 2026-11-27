package com.hrms.common.events;

/**
 * Reacts to events from this service's outbox. Each handler runs in its own transaction and at most
 * once per event (tracked in {@code processed_event} by {@link #name()}), with the event's tenant set
 * in {@code TenantContext}. Throwing makes the event retry later with backoff.
 *
 * <pre>
 * &#64;Component
 * class SendWelcomeEmail implements EventHandler {
 *     public String name() { return "send-welcome-email"; }
 *     public boolean handles(String type) { return type.equals("corehr.employee.joined.v1"); }
 *     public void handle(EventEnvelope e) { var joined = e.dataAs(EmployeeJoined.class); ... }
 * }
 * </pre>
 */
public interface EventHandler {

    /** Stable, unique id. Renaming it makes the handler process old events again. */
    String name();

    boolean handles(String eventType);

    void handle(EventEnvelope event) throws Exception;
}
