package app.myliberty.easy_records.organizations.rest.endpoints.retail

import app.myliberty.easy_records.organizations.business.retail.product_category.api.ProductCategoryInsertDto
import app.myliberty.easy_records.organizations.business.retail.product_category.api.ProductCategoryResponseDto
import app.myliberty.easy_records.organizations.business.retail.product_category.api.ProductCategoryService
import app.myliberty.easy_records.organizations.business.retail.product_category.api.ProductCategoryUpdateDto
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@RequiresModule(Module.INVENTORY_MANAGEMENT)
@RestController
@RequestMapping("secured/product-category")
class ProductCategoryEndpoint(private val productCategoryService: ProductCategoryService) {

    @PostMapping
    fun createCategory(@RequestBody productCategoryInsertDto: ProductCategoryInsertDto): ProductCategoryResponseDto =
        productCategoryService.createCategory(productCategoryInsertDto)

    @PutMapping
    fun updateCategory(@RequestBody productCategoryDto: ProductCategoryUpdateDto): ProductCategoryResponseDto =
        productCategoryService.updateCategory(productCategoryDto)

    @GetMapping
    fun getAllCategories(): Collection<ProductCategoryResponseDto> =
        productCategoryService.getAllCategories()

    @DeleteMapping("{id}")
    fun deleteCategory(@PathVariable id: UUID): ResponseEntity<HttpStatusCode> {
        productCategoryService.deleteCategory(id)
        return ResponseEntity(HttpStatus.NO_CONTENT)
    }
}
