package app.myliberty.easy_records.cucumber.config

import io.cucumber.spring.CucumberContextConfiguration
import app.myliberty.easy_records.TestMockBeansConfiguration
import app.myliberty.easy_records.locations.business.retail.sale_activity.SaleActivityRepository
import app.myliberty.easy_records.cucumber.support.initialization.ContainerInitializer
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean


// Spied so a scenario can stop sale activity from being saved; every other scenario gets the real repository.
@MockitoSpyBean(types = [SaleActivityRepository::class])
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test", "cucumber")
@Import(TestMockBeansConfiguration::class, TestSecurityConfiguration::class, TestAsyncConfiguration::class)
@ContextConfiguration(initializers = [ContainerInitializer::class])
class CucumberSpringConfiguration
