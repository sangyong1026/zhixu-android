package site.sangyong.zhixu.core.platform

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSDate
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSUUID
import platform.Foundation.timeIntervalSince1970

actual fun platformCurrentEpochMillis(): Long =
    (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual fun platformName(): String = "iOS"

actual fun createPlatformHttpClientEngine(): HttpClientEngineFactory<*> = Darwin

actual fun createPlatformHttpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(Darwin) {
        engine {
            configureSession {
                setHTTPShouldSetCookies(false)
                setHTTPCookieStorage(null)
                setURLCache(null)
                setRequestCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
            }
        }
        block()
    }

actual fun platformRandomUuid(): String = NSUUID().UUIDString()
