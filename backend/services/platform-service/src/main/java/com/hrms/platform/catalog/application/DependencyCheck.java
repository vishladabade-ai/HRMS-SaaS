package com.hrms.platform.catalog.application;

import java.util.Map;
import java.util.Set;

/**
 * Result of checking a proposed plan's modules.
 *
 * @param valid true when nothing is missing
 * @param missing per selected module, what it still needs
 * @param completeSet what the tenant would actually get (selection + dependencies + always-included)
 */
public record DependencyCheck(boolean valid, Map<String, Set<String>> missing, Set<String> completeSet) {}
