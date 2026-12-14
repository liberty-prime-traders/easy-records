package app.myliberty.easy_records.util.business.mappers

import org.mapstruct.Qualifier
import org.springframework.stereotype.Component

@Qualifier
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.FUNCTION)
annotation class EmptyList

@Component
object CollectionQualifier {
    @EmptyList
    fun <T> emptyListFor(source: Any): List<T> = emptyList()
}
