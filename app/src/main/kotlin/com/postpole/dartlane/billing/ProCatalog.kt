package com.postpole.dartlane.billing

/**
 * Switch for everything that sells or shows Pro (the Settings upgrade row and the Pro route).
 * Stays off until the Pro offer is cleared to ship; the template's placeholder features must
 * never be visible.
 */
object ProCatalog {
    val ENABLED: Boolean = false
}
