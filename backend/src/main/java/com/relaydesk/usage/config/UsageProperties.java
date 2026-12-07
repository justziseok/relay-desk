package com.relaydesk.usage.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** usage.default-monthly-limit-tokens=200000, usage.rate-limit.member-per-minute=20, usage.rate-limit.department-per-minute=200 */
@ConfigurationProperties("usage")
public record UsageProperties(long defaultMonthlyLimitTokens, RateLimit rateLimit) {
    public UsageProperties {
        if (defaultMonthlyLimitTokens < 0) {
            throw new IllegalArgumentException("기본 한도는 0 이상이어야 합니다: " + defaultMonthlyLimitTokens);
        }
    }

    public record RateLimit(int memberPerMinute, int departmentPerMinute) {
    }
}
