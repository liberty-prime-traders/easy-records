package app.myliberty.easy_records.cross_tier.core.module

/**
 * A part of the product an organization or one of its locations has, resolved by the server so a client tests one value
 * and holds no composition logic. An organization has its business as a module; a location has that module, when the
 * organization runs the business the location belongs to, plus its capabilities.
 */
enum class Module {
    RETAIL,
    RENTAL,
    SELLING
}
