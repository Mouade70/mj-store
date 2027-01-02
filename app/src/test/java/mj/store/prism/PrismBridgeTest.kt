package mj.store.prism

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Eligibility is pure: these run before (and without) libprism_mobile.so. */
class PrismBridgeTest {
    private fun reason(
        url: String = "https://github.com/example/app/releases/download/v1/app.apk",
        auth: Boolean = false,
        sdk: Int = 35,
        abis: Array<String> = arrayOf("arm64-v8a"),
        enabled: Boolean = true,
    ) = PrismBridge.ineligibleReason(url, auth, sdk, abis, enabled)

    @Test fun plainHttpsOnArm64IsEligible() = assertNull(reason())

    @Test fun x8664IsEligible() = assertNull(reason(abis = arrayOf("x86_64")))

    @Test fun authTokenDownloadsStayOnKotlinEngine() = assertNotNull(reason(auth = true))

    @Test fun preApi29StaysOnKotlinEngine() = assertNotNull(reason(sdk = 28))

    @Test fun armeabiV7aIsEligibleSince52() =
        assertNull(reason(abis = arrayOf("armeabi-v7a")))

    @Test fun armeabiV7aPreApi29StaysOnKotlinEngine() =
        assertNotNull(reason(abis = arrayOf("armeabi-v7a"), sdk = 28))

    @Test fun nonHttpStaysOnKotlinEngine() =
        assertNotNull(reason(url = "magnet:?xt=urn:btih:example"))

    @Test fun killSwitchDisablesPrism() = assertNotNull(reason(enabled = false))
}
