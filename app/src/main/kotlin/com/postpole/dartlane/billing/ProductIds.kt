package com.postpole.dartlane.billing

import com.postpole.dartlane.BuildConfig

/** Play product ids of the one-time purchases. */
object ProductIds {
    val PRO: String = BuildConfig.PRO_PRODUCT_ID
    val REMOVE_ADS: String = BuildConfig.REMOVE_ADS_PRODUCT_ID
    val ALL: List<String> = listOf(PRO, REMOVE_ADS)
}
