package app.myliberty.easy_records.organizations.business.retail.product_bulk_import

import app.myliberty.easy_records.organizations.business.retail.product.api.OrganizationProductDataFetcher
import app.myliberty.easy_records.organizations.business.retail.product_bulk_import.api.BulkProductImportRequestDto
import app.myliberty.easy_records.organizations.business.retail.product_bulk_import.api.ProductBulkInsertDto
import app.myliberty.easy_records.organizations.business.retail.product_bulk_import.api.ProductCategoryBulkInsertDto
import app.myliberty.easy_records.organizations.business.retail.product_bulk_import.api.ProductGroupBulkInsertDto
import app.myliberty.easy_records.organizations.business.retail.product_category.api.ProductCategoryDto
import app.myliberty.easy_records.organizations.business.retail.product_category.api.ProductCategoryService
import app.myliberty.easy_records.organizations.business.retail.product_group.api.ProductGroupDto
import app.myliberty.easy_records.organizations.business.retail.product_group.api.ProductGroupDataFetcher
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueFetcher
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueResponseDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.UUID

class BulkProductImportValidatorTest {

    private lateinit var productCategoryService: ProductCategoryService
    private lateinit var productGroupDataFetcher: ProductGroupDataFetcher
    private lateinit var organizationProductDataFetcher: OrganizationProductDataFetcher
    private lateinit var unitValueFetcher: UnitValueFetcher
    private lateinit var validator: BulkProductImportValidator

    @BeforeEach
    fun setUp() {
        productCategoryService = mock(ProductCategoryService::class.java)
        productGroupDataFetcher = mock(ProductGroupDataFetcher::class.java)
        organizationProductDataFetcher = mock(OrganizationProductDataFetcher::class.java)
        unitValueFetcher = mock(UnitValueFetcher::class.java)
        validator = BulkProductImportValidator(
            productCategoryService, productGroupDataFetcher, organizationProductDataFetcher, unitValueFetcher
        )

        `when`(productCategoryService.getAllCategoryDtos()).thenReturn(emptyList())
        `when`(productGroupDataFetcher.getAllGroupDtos()).thenReturn(emptyList())
        `when`(unitValueFetcher.getAllUnitValues()).thenReturn(emptyList())
        `when`(organizationProductDataFetcher.isDuplicateProductName(anyString())).thenReturn(false)
    }

    private fun categoryDto(name: String) = ProductCategoryDto(
        id = UUID.randomUUID(), createdById = UUID.randomUUID(), createdOn = OffsetDateTime.now(),
        referenceNumber = "ref", categoryName = name, description = null
    )

    private fun groupDto(name: String, categoryId: UUID) = ProductGroupDto(
        id = UUID.randomUUID(), createdById = UUID.randomUUID(), createdOn = OffsetDateTime.now(),
        referenceNumber = "ref", groupName = name, description = null, categoryId = categoryId
    )

    private fun unitValueDto(code: String) = UnitValueResponseDto(
        id = UUID.randomUUID(), name = code, code = code, description = null, baseUnit = null, baseUnitName = null,
        unitsOfBasePerUnit = null, createdBy = "someone", createdOn = OffsetDateTime.now(),
        unitGroupId = UUID.randomUUID(), referenceNumber = "ref", systemDefined = false
    )

    @Test
    fun `valid payload produces no errors`() {
        `when`(unitValueFetcher.getAllUnitValues()).thenReturn(listOf(unitValueDto("jc-jug")))

        val request = BulkProductImportRequestDto(
            categories = listOf(ProductCategoryBulkInsertDto(name = "Beverages")),
            productGroups = listOf(ProductGroupBulkInsertDto(name = "Soft Drinks", categoryName = "Beverages")),
            products = listOf(ProductBulkInsertDto(name = "Juice Cola", groupName = "Soft Drinks", unitCode = "jc-jug"))
        )

        val errors = validator.validate(request)

        assertEquals(emptyList<String>(), errors)
    }

    @Test
    fun `category without a name is reported`() {
        val request = BulkProductImportRequestDto(categories = listOf(ProductCategoryBulkInsertDto(name = null)))

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("name is required") })
    }

    @Test
    fun `duplicate category name within the payload is reported`() {
        val request = BulkProductImportRequestDto(
            categories = listOf(ProductCategoryBulkInsertDto(name = "Beverages"), ProductCategoryBulkInsertDto(name = "beverages"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("duplicates category name") })
    }

    @Test
    fun `product group with an unresolvable categoryName is reported`() {
        val request = BulkProductImportRequestDto(
            productGroups = listOf(ProductGroupBulkInsertDto(name = "Soft Drinks", categoryName = "Nonexistent"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("categoryName 'Nonexistent'") })
    }

    @Test
    fun `product group can resolve categoryName against an existing category`() {
        `when`(productCategoryService.getAllCategoryDtos()).thenReturn(listOf(categoryDto("Beverages")))
        val request = BulkProductImportRequestDto(
            productGroups = listOf(ProductGroupBulkInsertDto(name = "Soft Drinks", categoryName = "Beverages"))
        )

        val errors = validator.validate(request)

        assertEquals(emptyList<String>(), errors)
    }

    @Test
    fun `product with a name that already exists in the DB is reported`() {
        `when`(organizationProductDataFetcher.isDuplicateProductName("Juice Cola")).thenReturn(true)
        val existingCategory = categoryDto("Beverages")
        `when`(productGroupDataFetcher.getAllGroupDtos())
            .thenReturn(listOf(groupDto("Soft Drinks", existingCategory.id)))
        `when`(unitValueFetcher.getAllUnitValues()).thenReturn(listOf(unitValueDto("jc-jug")))

        val request = BulkProductImportRequestDto(
            products = listOf(ProductBulkInsertDto(name = "Juice Cola", groupName = "Soft Drinks", unitCode = "jc-jug"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("already exists") })
    }

    @Test
    fun `product with an unresolvable unitCode is reported`() {
        val existingCategory = categoryDto("Beverages")
        `when`(productGroupDataFetcher.getAllGroupDtos())
            .thenReturn(listOf(groupDto("Soft Drinks", existingCategory.id)))

        val request = BulkProductImportRequestDto(
            products = listOf(ProductBulkInsertDto(name = "Juice Cola", groupName = "Soft Drinks", unitCode = "missing-code"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("unitCode 'missing-code'") })
    }

    @Test
    fun `product group without a name is reported`() {
        val request = BulkProductImportRequestDto(
            productGroups = listOf(ProductGroupBulkInsertDto(name = null, categoryName = "Beverages"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("Product group at position 1: name is required") })
    }

    @Test
    fun `product group without a categoryName is reported`() {
        val request = BulkProductImportRequestDto(
            productGroups = listOf(ProductGroupBulkInsertDto(name = "Soft Drinks", categoryName = null))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("Product group at position 1: categoryName is required") })
    }

    @Test
    fun `duplicate product group name within the payload is reported`() {
        `when`(productCategoryService.getAllCategoryDtos()).thenReturn(listOf(categoryDto("Beverages")))
        val request = BulkProductImportRequestDto(
            productGroups = listOf(
                ProductGroupBulkInsertDto(name = "Soft Drinks", categoryName = "Beverages"),
                ProductGroupBulkInsertDto(name = "soft drinks", categoryName = "Beverages")
            )
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("duplicates product group name") })
    }

    @Test
    fun `product group can resolve categoryName against a category in the same payload`() {
        val request = BulkProductImportRequestDto(
            categories = listOf(ProductCategoryBulkInsertDto(name = "Beverages")),
            productGroups = listOf(ProductGroupBulkInsertDto(name = "Soft Drinks", categoryName = "Beverages"))
        )

        val errors = validator.validate(request)

        assertEquals(emptyList<String>(), errors)
    }

    @Test
    fun `product without a name is reported`() {
        val request = BulkProductImportRequestDto(
            products = listOf(ProductBulkInsertDto(name = null, groupName = "Soft Drinks", unitCode = "jc-jug"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("Product at position 1: name is required") })
    }

    @Test
    fun `product without a groupName is reported`() {
        val request = BulkProductImportRequestDto(
            products = listOf(ProductBulkInsertDto(name = "Juice Cola", groupName = null, unitCode = "jc-jug"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("Product at position 1: groupName is required") })
    }

    @Test
    fun `product without a unitCode is reported`() {
        val request = BulkProductImportRequestDto(
            products = listOf(ProductBulkInsertDto(name = "Juice Cola", groupName = "Soft Drinks", unitCode = null))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("Product at position 1: unitCode is required") })
    }

    @Test
    fun `duplicate product name within the payload is reported and the DB check is skipped`() {
        val existingCategory = categoryDto("Beverages")
        `when`(productGroupDataFetcher.getAllGroupDtos())
            .thenReturn(listOf(groupDto("Soft Drinks", existingCategory.id)))
        `when`(unitValueFetcher.getAllUnitValues()).thenReturn(listOf(unitValueDto("jc-jug")))

        val request = BulkProductImportRequestDto(
            products = listOf(
                ProductBulkInsertDto(name = "Juice Cola", groupName = "Soft Drinks", unitCode = "jc-jug"),
                ProductBulkInsertDto(name = "juice cola", groupName = "Soft Drinks", unitCode = "jc-jug")
            )
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("duplicates product name") })
        verify(organizationProductDataFetcher, never()).isDuplicateProductName("juice cola")
    }

    @Test
    fun `product can resolve groupName against a group in the same payload`() {
        `when`(unitValueFetcher.getAllUnitValues()).thenReturn(listOf(unitValueDto("jc-jug")))
        val request = BulkProductImportRequestDto(
            productGroups = listOf(ProductGroupBulkInsertDto(name = "Soft Drinks", categoryName = "Beverages")),
            products = listOf(ProductBulkInsertDto(name = "Juice Cola", groupName = "Soft Drinks", unitCode = "jc-jug"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.none { it.contains("does not match any product group") })
    }

    @Test
    fun `product with an unresolvable groupName is reported`() {
        `when`(unitValueFetcher.getAllUnitValues()).thenReturn(listOf(unitValueDto("jc-jug")))
        val request = BulkProductImportRequestDto(
            products = listOf(ProductBulkInsertDto(name = "Juice Cola", groupName = "Nonexistent", unitCode = "jc-jug"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("groupName 'Nonexistent'") })
    }

    @Test
    fun `every problem across categories, groups, and products is collected, not just the first`() {
        val request = BulkProductImportRequestDto(
            categories = listOf(ProductCategoryBulkInsertDto(name = null)),
            productGroups = listOf(ProductGroupBulkInsertDto(name = null, categoryName = "Beverages")),
            products = listOf(ProductBulkInsertDto(name = null, groupName = "Soft Drinks", unitCode = "jc-jug"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.contains("Category at position 1: name is required") })
        assertTrue(errors.any { it.contains("Product group at position 1: name is required") })
        assertTrue(errors.any { it.contains("Product at position 1: name is required") })
        assertEquals(3, errors.size)
    }

    @Test
    fun `names that differ only in punctuation or case are duplicates within the payload`() {
        `when`(unitValueFetcher.getAllUnitValues()).thenReturn(listOf(unitValueDto("pc")))
        val request = BulkProductImportRequestDto(
            categories = listOf(ProductCategoryBulkInsertDto(name = "Fresh Dairy"), ProductCategoryBulkInsertDto(name = "fresh-dairy")),
            productGroups = listOf(
                ProductGroupBulkInsertDto(name = "Soft Drinks", categoryName = "Fresh Dairy"),
                ProductGroupBulkInsertDto(name = "soft_drinks", categoryName = "Fresh Dairy")
            ),
            products = listOf(
                ProductBulkInsertDto(name = "Whole Milk", groupName = "Soft Drinks", unitCode = "pc"),
                ProductBulkInsertDto(name = "Whole-Milk!", groupName = "Soft Drinks", unitCode = "pc")
            )
        )

        val errors = validator.validate(request)

        assertTrue(errors.any { it.startsWith("Category at position 2: duplicates category name") })
        assertTrue(errors.any { it.startsWith("Product group at position 2: duplicates product group name") })
        assertTrue(errors.any { it.startsWith("Product at position 2: duplicates product name") })
    }

    @Test
    fun `names without a letter or digit are reported`() {
        `when`(unitValueFetcher.getAllUnitValues()).thenReturn(listOf(unitValueDto("pc")))
        val request = BulkProductImportRequestDto(
            categories = listOf(ProductCategoryBulkInsertDto(name = "---")),
            productGroups = listOf(ProductGroupBulkInsertDto(name = "***", categoryName = "---")),
            products = listOf(ProductBulkInsertDto(name = "!!!", groupName = "***", unitCode = "pc"))
        )

        val errors = validator.validate(request)

        assertTrue(errors.contains("Category at position 1: name must contain at least one letter or digit"))
        assertTrue(errors.contains("Product group at position 1: name must contain at least one letter or digit"))
        assertTrue(errors.contains("Product at position 1: name must contain at least one letter or digit"))
    }

    @Test
    fun `a group and a category resolve against existing rows that differ only in punctuation`() {
        val existingCategory = categoryDto("Fresh Dairy")
        `when`(productCategoryService.getAllCategoryDtos()).thenReturn(listOf(existingCategory))
        `when`(productGroupDataFetcher.getAllGroupDtos())
            .thenReturn(listOf(groupDto("Soft Drinks", existingCategory.id)))
        `when`(unitValueFetcher.getAllUnitValues()).thenReturn(listOf(unitValueDto("pc")))
        val request = BulkProductImportRequestDto(
            productGroups = listOf(ProductGroupBulkInsertDto(name = "Other Group", categoryName = "fresh-dairy")),
            products = listOf(ProductBulkInsertDto(name = "Whole Milk", groupName = "soft_drinks", unitCode = "pc"))
        )

        val errors = validator.validate(request)

        assertEquals(emptyList<String>(), errors)
    }
}
