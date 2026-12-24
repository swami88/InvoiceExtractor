# Copilot instructions

## Build and test

- Use Java 25. Maven must run with `JAVA_HOME` pointing to the Java 25 JDK; verify with `.\mvnw.cmd -version`.
- Run the full build and test suite with `.\mvnw.cmd clean verify`.
- Run the context-load test alone with `.\mvnw.cmd -Dtest=InvoiceExtractorApplicationTests test`.
- The repository has no configured lint or formatting command.

## Architecture

- This is a Spring Boot 4.2.0 application built with Maven and Java 25.
- `InvoiceExtractorApplication` is the `@SpringBootApplication` entry point. Spring component scanning starts from `com.invextract.invoice_extractor`.
- The project currently has Spring MVC and Spring Data JPA starters but no application controllers, services, entities, repositories, or database configuration yet.
- Runtime configuration is currently limited to `src/main/resources/application.properties`, which sets the application name.

## Conventions and current test setup

- Keep application code under the `com.invextract.invoice_extractor` package so it remains under the boot application's component-scan root.
- The current `InvoiceExtractorApplicationTests` is a context smoke test. It excludes `DataSourceAutoConfiguration` and `HibernateJpaAutoConfiguration` because the project has no configured datasource or database driver.
- If persistence is introduced, add the database dependency and datasource configuration, then revisit that test exclusion rather than silently preserving a context that does not exercise JPA.
- Use the Maven wrapper (`mvnw.cmd` on Windows) so the project uses the repository-pinned Maven version.
