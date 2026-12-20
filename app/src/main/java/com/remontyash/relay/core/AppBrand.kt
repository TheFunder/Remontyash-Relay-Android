package com.remontyash.relay.core

object AppBrand {
    const val NAME = "ASTAT"
    const val RELEASE_VERSION = "3.4.0"
    const val GITHUB_REPO = "TheFunder/ASTAT-Android"
    const val LEGACY_GITHUB_REPO = "TheFunder/Remontyash-Relay-Android"
    const val UPDATE_LATEST_URL =
        "https://api.github.com/repos/$GITHUB_REPO/releases/latest"

    fun userAgent(version: String): String = "ASTAT-Android/$version"
}
