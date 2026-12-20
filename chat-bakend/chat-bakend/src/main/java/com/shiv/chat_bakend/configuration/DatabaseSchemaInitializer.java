package com.shiv.chat_bakend.configuration;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Safely initializes a genuinely empty database from {@code sql/init-schema.sql}
 * strictly BEFORE Hibernate's {@code EntityManagerFactory} runs {@code ddl-auto=validate}.
 *
 * <p>Guarantees:</p>
 * <ul>
 *   <li>Runs only when the target catalog/schema has 0 user tables (fresh database).</li>
 *   <li>Repeated startups against an already-initialized database skip the script completely
 *       and never destroy, drop, or alter existing data.</li>
 *   <li>Any missing script or SQL error stops application startup immediately with a clear error.</li>
 *   <li>Does NOT execute versioned migration scripts (e.g., {@code V2__auth_security_upgrade.sql}).</li>
 *   <li>Does NOT rely on Hibernate {@code ddl-auto=create}, {@code create-drop}, or {@code update}.</li>
 * </ul>
 */
@Configuration
@Slf4j
public class DatabaseSchemaInitializer {

    public static final String INITIALIZER_BEAN_NAME = "freshDatabaseSchemaInitializer";

    @Bean(name = INITIALIZER_BEAN_NAME)
    public SchemaInitializationStatus freshDatabaseSchemaInitializer(
            DataSource dataSource,
            ResourceLoader resourceLoader,
            @Value("${app.db.init-schema.enabled:true}") boolean enabled,
            @Value("${app.db.init-schema.location:classpath:sql/init-schema.sql}") String scriptLocation
    ) {
        if (!enabled) {
            log.info("Fresh database schema bootstrap is disabled (app.db.init-schema.enabled=false).");
            return new SchemaInitializationStatus(false, 0);
        }

        int existingTableCount = countTables(dataSource);
        if (existingTableCount > 0) {
            log.info("Database schema already initialized ({} table(s) found); skipping {}.",
                    existingTableCount, scriptLocation);
            return new SchemaInitializationStatus(false, existingTableCount);
        }

        Resource script = resourceLoader.getResource(scriptLocation);
        if (!script.exists() || !script.isReadable()) {
            throw new IllegalStateException(
                    "Fresh database initialization failed: schema script not found or unreadable at " + scriptLocation
            );
        }

        log.info("Empty database detected (0 tables). Initializing schema from {} ...", scriptLocation);
        try {
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
            populator.setContinueOnError(false);
            populator.setIgnoreFailedDrops(false);
            populator.setSqlScriptEncoding("UTF-8");
            populator.addScript(script);
            populator.execute(dataSource);
        } catch (Exception ex) {
            throw new IllegalStateException(
                    "Fresh database initialization failed while executing " + scriptLocation + ": " + ex.getMessage(),
                    ex
            );
        }

        int createdTableCount = countTables(dataSource);
        if (createdTableCount == 0) {
            throw new IllegalStateException(
                    "Fresh database initialization completed without creating any tables from " + scriptLocation
            );
        }
        log.info("Fresh database schema initialization succeeded ({} table(s) present).", createdTableCount);
        return new SchemaInitializationStatus(true, createdTableCount);
    }

    /**
     * Ensures {@code entityManagerFactory} depends on {@link #INITIALIZER_BEAN_NAME}
     * so schema bootstrap always completes before Hibernate runs {@code ddl-auto=validate}.
     */
    @Bean
    public static BeanFactoryPostProcessor entityManagerFactoryDependsOnSchemaInitializer() {
        return (ConfigurableListableBeanFactory beanFactory) -> {
            if (!beanFactory.containsBeanDefinition("entityManagerFactory")) {
                return;
            }
            BeanDefinition emfDef = beanFactory.getBeanDefinition("entityManagerFactory");
            String[] existing = emfDef.getDependsOn();
            List<String> dependsOn = existing == null
                    ? new ArrayList<>()
                    : new ArrayList<>(Arrays.asList(existing));
            if (!dependsOn.contains(INITIALIZER_BEAN_NAME)) {
                dependsOn.add(INITIALIZER_BEAN_NAME);
                emfDef.setDependsOn(dependsOn.toArray(String[]::new));
            }
        };
    }

    private static int countTables(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            String catalog = StringUtils.hasText(connection.getCatalog()) ? connection.getCatalog() : null;
            DatabaseMetaData metaData = connection.getMetaData();
            int count = 0;
            try (ResultSet tables = metaData.getTables(catalog, null, "%", new String[]{"TABLE"})) {
                while (tables.next()) {
                    count++;
                }
            }
            return count;
        } catch (SQLException ex) {
            throw new IllegalStateException(
                    "Failed to inspect target database schema before initialization: " + ex.getMessage(),
                    ex
            );
        }
    }

    public record SchemaInitializationStatus(boolean executed, int tableCount) {}
}
