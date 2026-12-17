package app.myliberty.easy_records.platform.business.jurisdiction

import app.myliberty.easy_records.platform.business.jurisdiction.api.JurisdictionDto
import app.myliberty.easy_records.platform.business.jurisdiction_type.api.JurisdictionTypeService
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class JurisdictionValidator(
    private val jurisdictionCache: JurisdictionCache,
    private val jurisdictionTypeService: JurisdictionTypeService
) {

    fun validateName(name: String) {
        StringUtils.requireHasValue(name, "Name must not be blank")
    }

    fun validateCode(code: String?, selfId: UUID? = null, existingCode: String? = null) {
        if (code == null) {
            if (existingCode != null) throw LibertyGenericException("The code of a jurisdiction cannot be changed once set")
            return
        }
        if (!ISO_3166_CODE.matches(code))
            throw LibertyGenericException("Code must be an ISO 3166 code such as KE or KE-110")
        if (existingCode != null && existingCode != code)
            throw LibertyGenericException("The code of a jurisdiction cannot be changed once set")
        if (jurisdictionCache.getAll().any { it.code == code && it.id != selfId })
            throw LibertyGenericException("A jurisdiction with code '$code' already exists")
    }

    fun validateTypeExists(jurisdictionTypeId: UUID) {
        if (jurisdictionTypeService.getAll().none { it.id == jurisdictionTypeId })
            throw LibertyGenericException("Jurisdiction type not found")
    }

    fun validateParent(parentJurisdictionId: UUID?, selfId: UUID? = null) {
        if (parentJurisdictionId == null) return
        if (parentJurisdictionId == selfId)
            throw LibertyGenericException("A jurisdiction cannot be its own parent")
        val allJurisdictions = jurisdictionCache.getAll()
        if (allJurisdictions.none { it.id == parentJurisdictionId })
            throw LibertyGenericException("Parent jurisdiction not found")
        if (selfId != null) {
            blockCircularAncestry(parentJurisdictionId, selfId, allJurisdictions)
        }
    }

    private fun blockCircularAncestry(
        potentialParentId: UUID,
        selfId: UUID,
        allJurisdictions: Collection<JurisdictionDto>
    ) {
        var currentParentId: UUID? = potentialParentId
        while (currentParentId != null) {
            if (currentParentId == selfId) {
                val parentName = allJurisdictions.firstOrNull { it.id == potentialParentId }?.name
                val childName = allJurisdictions.firstOrNull { it.id == currentParentId }?.name
                throw LibertyGenericException("Circular hierarchy detected: $parentName cannot be set as parent of $childName because it is a descendant of $childName")
            }
            currentParentId = allJurisdictions.firstOrNull { it.id == currentParentId }?.parentJurisdictionId
        }
    }

    private companion object {
        val ISO_3166_CODE = Regex("^[A-Z]{2}(-[A-Z0-9]{1,3})?$")
    }
}
