package com.zenspace.focus

import com.zenspace.focus.util.SystemPackages
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemPackagesTest {

    @Test
    fun isCallOrEmergency_blocksSpoofedThirdPartyPackagesWithoutSystemContext() {
        assertTrue(SystemPackages.isCallOrEmergency("com.android.phone"))
        assertTrue(SystemPackages.isCallOrEmergency("com.android.emergency"))
        assertTrue(SystemPackages.isCallOrEmergency("com.vivo.dialer"))

        // 第三方恶意包名含 dialer/emergency 关键词不应被无条件放行
        assertFalse(SystemPackages.isCallOrEmergency("com.evil.dialer.browser"))
        assertFalse(SystemPackages.isCallOrEmergency("com.fake.emergency.game"))
        assertFalse(SystemPackages.isCallOrEmergency("com.tencent.mm"))
    }

    @Test
    fun isAllowedInLightZen_enforcesWhitelistAndEssentials() {
        val own = "com.zenspace.focus"
        val whitelist = setOf("com.example.notes")
        assertTrue(SystemPackages.isAllowedInLightZen(own, own, whitelist))
        assertTrue(SystemPackages.isAllowedInLightZen("com.example.notes", own, whitelist))
        assertTrue(SystemPackages.isAllowedInLightZen("com.android.phone", own, whitelist))
        assertFalse(SystemPackages.isAllowedInLightZen("com.evil.dialer.app", own, whitelist))
        assertFalse(SystemPackages.isAllowedInLightZen("com.ss.android.ugc.aweme", own, whitelist))
    }
}
