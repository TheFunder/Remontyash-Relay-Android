package com.remontyash.relay.core

object AppBrand {
    const val NAME = "ASTAT"
    const val ELEMENT_SYMBOL = "85 At"
    const val ELEMENT_NUMBER = 85
    const val RELEASE_VERSION = "3.0.2"
    const val UPDATE_LATEST_URL =
        "https://api.github.com/repos/TheFunder/Remontyash-Relay-Android/releases/latest"

    fun userAgent(version: String): String = "ASTAT-Android/$version"
}
