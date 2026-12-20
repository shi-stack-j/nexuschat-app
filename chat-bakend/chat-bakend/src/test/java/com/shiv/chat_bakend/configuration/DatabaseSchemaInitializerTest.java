package com.shiv.chat_bakend.configuration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.GenericBeanDefinition;
import org.springframework.core.io.DefaultResourceLoader;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DatabaseSchemaInitializerTest {

    private final DatabaseSchemaInitializer config = new DatabaseSchemaInitializer();
    private final DefaultResourceLoader resourceLoader = new DefaultResourceLoader();

    @Test
    void skipsInitializationWhenTablesAlreadyExist() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        DatabaseMetaData metaData = mock(DatabaseMetaData.class);
        ResultSet rs = mock(ResultSet.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getCatalog()).thenReturn("chat_app");
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getTables(eq("chat_app"), eq(null), eq("%"), any())).thenReturn(rs);
        // Simulate 2 existing tables
        when(rs.next()).thenReturn(true, true, false);

        DatabaseSchemaInitializer.SchemaInitializationStatus status =
                config.freshDatabaseSchemaInitializer(dataSource, resourceLoader, true, "classpath:sql/init-schema.sql");

        assertFalse(status.executed());
        assertEquals(2, status.tableCount());
        verify(connection, never()).createStatement();
    }

    @Test
    void skipsInitializationWhenDisabled() {
        DataSource dataSource = mock(DataSource.class);
        DatabaseSchemaInitializer.SchemaInitializationStatus status =
                config.freshDatabaseSchemaInitializer(dataSource, resourceLoader, false, "classpath:sql/init-schema.sql");

        assertFalse(status.executed());
        assertEquals(0, status.tableCount());
        verifyNoInteractions(dataSource);
    }

    @Test
    void failsStartupWithClearErrorWhenScriptIsMissingOnEmptyDatabase() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        DatabaseMetaData metaData = mock(DatabaseMetaData.class);
        ResultSet rs = mock(ResultSet.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getCatalog()).thenReturn("chat_app");
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getTables(eq("chat_app"), eq(null), eq("%"), any())).thenReturn(rs);
        when(rs.next()).thenReturn(false); // 0 tables

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> config.freshDatabaseSchemaInitializer(
                        dataSource, resourceLoader, true, "classpath:sql/does-not-exist.sql")
        );
        assertTrue(ex.getMessage().contains("not found or unreadable"));
    }

    @Test
    void registersSchemaInitializerDependencyOnEntityManagerFactory() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        BeanDefinition emfDef = new GenericBeanDefinition();
        beanFactory.registerBeanDefinition("entityManagerFactory", emfDef);

        DatabaseSchemaInitializer.entityManagerFactoryDependsOnSchemaInitializer()
                .postProcessBeanFactory(beanFactory);

        String[] dependsOn = beanFactory.getBeanDefinition("entityManagerFactory").getDependsOn();
        assertNotNull(dependsOn);
        assertTrue(Arrays.asList(dependsOn).contains(DatabaseSchemaInitializer.INITIALIZER_BEAN_NAME));
    }
}
