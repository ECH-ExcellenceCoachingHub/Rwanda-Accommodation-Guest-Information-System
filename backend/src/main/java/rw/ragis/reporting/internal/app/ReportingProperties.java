package rw.ragis.reporting.internal.app;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Daily reporting rules (assumption A-18).
 *
 * @param dueHour      a day's report is due by this hour (Rwanda time) on the following day
 * @param backfillDays how many past days a facility may still submit a first report for
 * @param amendDays    how many days after the reported day an amendment is still accepted
 */
@ConfigurationProperties("ragis.reporting")
public record ReportingProperties(Integer dueHour, Integer backfillDays, Integer amendDays) {

    public ReportingProperties {
        dueHour = dueHour == null ? 12 : dueHour;
        backfillDays = backfillDays == null ? 30 : backfillDays;
        amendDays = amendDays == null ? 90 : amendDays;
        if (dueHour < 0 || dueHour > 23 || backfillDays < 1 || amendDays < 1) {
            throw new IllegalStateException("Invalid ragis.reporting settings");
        }
    }
}
