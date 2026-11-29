package app.myliberty.easy_records.configuration.datasource

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import javax.sql.DataSource

@Configuration
class TenantConnectionProviders {

    @Bean(value = [DataSourceBeanNames.ORGANIZATION_SCHEMA_CONNECTION_PROVIDER])
    fun organizationConnectionProvider(
        @Qualifier(DataSourceBeanNames.ORGANIZATION_SCHEMA_DATA_SOURCE)
        dataSource: DataSource,

        @Qualifier(DataSourceBeanNames.PLATFORM_SCHEMA_DATA_SOURCE)
        platformDataSource: DataSource
    ): TenantConnectionProvider {

        return TenantConnectionProvider(dataSource, platformSchemaNameOf(platformDataSource))
    }

    @Bean(value = [DataSourceBeanNames.LOCATION_SCHEMA_CONNECTION_PROVIDER])
    fun locationConnectionProvider(
        @Qualifier(DataSourceBeanNames.LOCATION_SCHEMA_DATA_SOURCE)
        dataSource: DataSource,

        @Qualifier(DataSourceBeanNames.PLATFORM_SCHEMA_DATA_SOURCE)
        platformDataSource: DataSource
    ): TenantConnectionProvider {

        return TenantConnectionProvider(dataSource, platformSchemaNameOf(platformDataSource))
    }

    private fun platformSchemaNameOf(platformDataSource: DataSource): String =
        platformDataSource.connection.use { connection ->
            connection.schema ?: DataSourceBeanNames.PLATFORM_SCHEMA_NAME
        }
}
