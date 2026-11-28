package app.myliberty.easy_records.locations.business.retail.sale.api

import app.myliberty.easy_records.locations.business.retail.sale.SaleLineCogsEntity
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineCogsRepository
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineEntity
import app.myliberty.easy_records.locations.business.retail.sale.SaleLineRepository
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

class SaleCostRestaterTest {

    private val saleLineRepository = mock(SaleLineRepository::class.java)
    private val saleLineCogsRepository = mock(SaleLineCogsRepository::class.java)
    private val saleCostRestater = SaleCostRestater(saleLineRepository, saleLineCogsRepository)

    private val saleLineId = UUID.randomUUID()

    @Test
    fun `the active cost row is replaced by one that moves by the revised layer's cost change`() {
        val saleLine = mock(SaleLineEntity::class.java)
        `when`(saleLine.id).thenReturn(saleLineId)
        `when`(saleLine.requiredReference()).thenReturn("SALN1")
        `when`(saleLineRepository.findByReferenceNumberIn(listOf("SALN1"))).thenReturn(listOf(saleLine))
        val activeCogs = SaleLineCogsEntity(saleLineId = saleLineId, cogsTotal = BigDecimal("100.0000"))
        `when`(saleLineCogsRepository.findBySaleLineIdInAndStatus(listOf(saleLineId), SaleLineCogsStatus.ACTIVE))
            .thenReturn(listOf(activeCogs))

        saleCostRestater.restate(listOf(SaleLineCostChange("SALN1", BigDecimal("75.4000"), BigDecimal("74.1000"))))

        val flippedCaptor = ArgumentCaptor.forClass(SaleLineCogsEntity::class.java)
        val insertedCaptor = ArgumentCaptor.forClass(SaleLineCogsEntity::class.java)
        verify(saleLineCogsRepository).saveAndFlush(flippedCaptor.capture())
        verify(saleLineCogsRepository).save(insertedCaptor.capture())
        assertEquals(SaleLineCogsStatus.REPLACED, flippedCaptor.value.status)
        assertEquals(SaleLineCogsStatus.ACTIVE, insertedCaptor.value.status)
        assertEquals(BigDecimal("98.7000"), insertedCaptor.value.cogsTotal)
    }

    @Test
    fun `a change that would leave a negative cost is refused`() {
        val saleLine = mock(SaleLineEntity::class.java)
        `when`(saleLine.id).thenReturn(saleLineId)
        `when`(saleLine.requiredReference()).thenReturn("SALN1")
        `when`(saleLineRepository.findByReferenceNumberIn(listOf("SALN1"))).thenReturn(listOf(saleLine))
        `when`(saleLineCogsRepository.findBySaleLineIdInAndStatus(listOf(saleLineId), SaleLineCogsStatus.ACTIVE))
            .thenReturn(listOf(SaleLineCogsEntity(saleLineId = saleLineId, cogsTotal = BigDecimal("10.00"))))

        assertThrows(LibertyGenericException::class.java) {
            saleCostRestater.restate(listOf(SaleLineCostChange("SALN1", BigDecimal("20.00"), BigDecimal("5.00"))))
        }
    }

    private fun lineWithCost(reference: String, cogsTotal: String?) {
        val saleLine = mock(SaleLineEntity::class.java)
        `when`(saleLine.id).thenReturn(saleLineId)
        `when`(saleLine.requiredReference()).thenReturn(reference)
        `when`(saleLineRepository.findByReferenceNumberIn(listOf(reference))).thenReturn(listOf(saleLine))
        val activeCosts = cogsTotal?.let { listOf(SaleLineCogsEntity(saleLineId = saleLineId, cogsTotal = BigDecimal(it))) }
        `when`(saleLineCogsRepository.findBySaleLineIdInAndStatus(listOf(saleLineId), SaleLineCogsStatus.ACTIVE))
            .thenReturn(activeCosts.orEmpty())
    }

    @Test
    fun `no changes read and write nothing`() {
        saleCostRestater.restate(emptyList())

        verifyNoInteractions(saleLineRepository, saleLineCogsRepository)
    }

    @Test
    fun `a change for a sale line that does not exist is refused naming it`() {
        `when`(saleLineRepository.findByReferenceNumberIn(listOf("SALN9"))).thenReturn(emptyList())

        val exception = assertThrows(LibertyGenericException::class.java) {
            saleCostRestater.restate(listOf(SaleLineCostChange("SALN9", BigDecimal.ONE, BigDecimal.ZERO)))
        }

        assertEquals("Sale line SALN9 not found", exception.message)
    }

    @Test
    fun `a change for a sale line with no active cost record is refused naming it`() {
        lineWithCost("SALN1", cogsTotal = null)

        val exception = assertThrows(LibertyGenericException::class.java) {
            saleCostRestater.restate(listOf(SaleLineCostChange("SALN1", BigDecimal.ONE, BigDecimal.ZERO)))
        }

        assertEquals("Sale line SALN1 has no cost record", exception.message)
    }

    @Test
    fun `a change that brings the cost down to exactly zero is accepted`() {
        lineWithCost("SALN1", cogsTotal = "10.0000")

        saleCostRestater.restate(listOf(SaleLineCostChange("SALN1", BigDecimal("10.0000"), BigDecimal.ZERO)))

        val insertedCaptor = ArgumentCaptor.forClass(SaleLineCogsEntity::class.java)
        verify(saleLineCogsRepository).save(insertedCaptor.capture())
        assertEquals(0, BigDecimal.ZERO.compareTo(insertedCaptor.value.cogsTotal))
    }
}
