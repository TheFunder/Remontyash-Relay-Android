package com.github.kr328.clash.core.bridge

import androidx.annotation.Keep

@Keep
interface TunInterface {
    fun markSocket(fd: Int)
    fun querySocketUid(protocol: Int, source: String, target: String): Int
}

@Keep
interface ProxyDelayCallback {
    fun report(proxyName: String, delayMs: Int, errMsg: String)
    fun complete(error: String?)
}

@Keep
interface FetchCallback {
    fun report(statusJson: String)
    fun complete(error: String?)
}

@Keep
interface LogcatInterface {
    fun received(jsonPayload: String)
}

@Keep
class ClashException(msg: String) : IllegalArgumentException(msg)
