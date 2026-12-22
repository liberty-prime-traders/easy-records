# System-wide delete request for org admin data

**Status:** Open. Medium priority.

Deleting org-level admin data (units, unit groups, reasons, products, contacts, accounts and similar) needs one submission-based flow instead of per-entity delete endpoints with their own usage checks.

- A delete is submitted as a request, not executed directly
- The request is checked for usage across every location schema before it can be approved
- One mechanism covers all org admin data
- Today `deleteUnitValue` (and similar) deletes without any usage check
