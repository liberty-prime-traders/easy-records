package app.myliberty.easy_records.configuration

import app.myliberty.easy_records.util.annotations.interceptors.ModuleGateInterceptor
import app.myliberty.easy_records.util.annotations.interceptors.StockCountFreezeInterceptor
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebMvcConfig(
    private val moduleGateInterceptor: ModuleGateInterceptor,
    private val stockCountFreezeInterceptor: StockCountFreezeInterceptor,
) : WebMvcConfigurer {

    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(moduleGateInterceptor)
        registry.addInterceptor(stockCountFreezeInterceptor)
    }
}
