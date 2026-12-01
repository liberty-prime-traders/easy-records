package app.myliberty.easy_records.configuration

import app.myliberty.easy_records.util.annotations.interceptors.FeatureGateInterceptor
import app.myliberty.easy_records.util.annotations.interceptors.EndpointAccessInterceptor
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebMvcConfig(
    private val featureGateInterceptor: FeatureGateInterceptor,
    private val endpointAccessInterceptor: EndpointAccessInterceptor,
) : WebMvcConfigurer {

    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(featureGateInterceptor)
        registry.addInterceptor(endpointAccessInterceptor)
    }
}
