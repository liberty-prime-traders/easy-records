package app.myliberty.easy_records.locations.rest.endpoints.retail

import app.myliberty.easy_records.locations.business.retail.catalog_sync.api.SyncLogUpdater
import app.myliberty.easy_records.locations.business.retail.catalog_sync.api.SyncInitiateType
import app.myliberty.easy_records.locations.business.retail.catalog_sync.api.SyncInitiator
import app.myliberty.easy_records.locations.business.retail.catalog_sync.api.SyncLogFetcher
import app.myliberty.easy_records.locations.business.retail.catalog_sync.api.SyncLogResponseDto
import app.myliberty.easy_records.locations.business.retail.catalog_sync.api.SyncRequestDto
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import app.myliberty.easy_records.util.annotations.RequiresModule
import app.myliberty.easy_records.cross_tier.core.module.Module

@RequiresModule(Module.INVENTORY_MANAGEMENT)
@RestController
@RequestMapping("secured/sync")
class SyncEndpoint(
  private val syncInitiator: SyncInitiator,
  private val syncLogFetcher: SyncLogFetcher,
  private val syncLogUpdater: SyncLogUpdater
) {

  @PostMapping
  fun initiateSync(@RequestBody request: SyncRequestDto): SyncLogResponseDto {
    return syncInitiator.initiate(request.tableName, request.syncMode, SyncInitiateType.USER)
  }

  @GetMapping
  fun getRecentSyncs(@RequestParam(defaultValue = "10") limit: Int): List<SyncLogResponseDto> {
    return syncLogFetcher.findTopN(limit)
  }

  @GetMapping("{syncLogId}")
  fun getSyncProgress(@PathVariable syncLogId: UUID): ResponseEntity<SyncLogResponseDto> {
    val response = syncLogFetcher.getSyncLogById(syncLogId)
    return if (response != null) {
      ResponseEntity.ok(response)
    } else {
      ResponseEntity.noContent().build()
    }
  }

  @PostMapping("{syncLogId}/cancel")
  fun cancelSync(@PathVariable syncLogId: UUID) {
    syncLogUpdater.requestCancellation(syncLogId)
  }
}
