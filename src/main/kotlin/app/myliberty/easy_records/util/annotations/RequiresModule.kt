package app.myliberty.easy_records.util.annotations

import app.myliberty.easy_records.cross_tier.core.module.Module

@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequiresModule(vararg val allOf: Module, val anyOf: Array<Module> = [])
