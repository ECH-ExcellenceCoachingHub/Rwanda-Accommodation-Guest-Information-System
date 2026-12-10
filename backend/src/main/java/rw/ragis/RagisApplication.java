package rw.ragis;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * RAGIS - Rwanda Accommodation and Guest Information System.
 *
 * <p>Modular monolith. Each direct sub-package of {@code rw.ragis} is an application module
 * (verified by Spring Modulith in {@code ModularityTests}). A module's top-level package is its
 * public API; everything under {@code .internal} is private to the module.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class RagisApplication {

    public static void main(String[] args) {
        SpringApplication.run(RagisApplication.class, args);
    }
}
