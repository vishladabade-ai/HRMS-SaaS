package com.hrms.common.web.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** {@code hrms.web.*} settings. */
@ConfigurationProperties("hrms.web")
public record HrmsWebProperties(@DefaultValue("20") int defaultPageSize, @DefaultValue("200") int maxPageSize) {}
