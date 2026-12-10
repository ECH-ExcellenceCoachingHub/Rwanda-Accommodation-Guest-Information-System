package rw.ragis.platform.internal;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Background jobs (expiry of self-registrations, report generation). */
@Configuration
@EnableScheduling
class SchedulingConfiguration {
}
