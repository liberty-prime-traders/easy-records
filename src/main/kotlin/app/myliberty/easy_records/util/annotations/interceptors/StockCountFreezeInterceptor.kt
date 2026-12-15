package app.myliberty.easy_records.util.annotations.interceptors

import app.myliberty.easy_records.locations.business.retail.stock_count.StockCountRepository
import app.myliberty.easy_records.locations.business.retail.stock_count.api.StockCountStatus
import app.myliberty.easy_records.util.annotations.AllowDuringStockCount
import app.myliberty.easy_records.util.annotations.FreezeStockWrites
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Component
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerInterceptor

@Component
class StockCountFreezeInterceptor(
    private val stockCountRepository: StockCountRepository
) : HandlerInterceptor {

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        if (handler !is HandlerMethod || request.method in READ_METHODS) return true
        if (handler.beanType.getAnnotation(FreezeStockWrites::class.java) == null ||
            handler.getMethodAnnotation(AllowDuringStockCount::class.java) != null
        ) return true
        if (stockCountRepository.findByStatusIn(FROZEN_STATUSES).isNotEmpty()) {
            throw LibertyGenericException("Stock count in progress. Stock writes are frozen.")
        }
        return true
    }

    companion object {
        private val FROZEN_STATUSES = setOf(
            StockCountStatus.OPEN,
            StockCountStatus.REVIEW,
            StockCountStatus.CLOSING
        )
        private val READ_METHODS = setOf("GET", "HEAD", "OPTIONS")
    }
}
