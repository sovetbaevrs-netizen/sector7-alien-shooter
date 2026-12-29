package com.orbitstrike.game

import org.junit.Assert.*
import org.junit.Test

class PushPolicyTest {
    @Test fun onlyRoy7AndItsFirebaseBuildCanRegister() {
        assertEquals(17, PushPolicy.ID)
        assertTrue(PushPolicy.supported("com.orbitstrike.game", true, true))
        assertFalse(PushPolicy.supported("com.orbitstrike.game.test2", true, true))
        assertFalse(PushPolicy.supported(PushPolicy.PACKAGE, false, true))
        assertFalse(PushPolicy.supported(PushPolicy.PACKAGE, true, false))
    }

    @Test fun onlyRegistrationEndpointsAcceptTheKey() {
        for (action in listOf("config","register","refresh","status","unregister")) {
            assertEquals("https://ads.24test.kz/api/v1/push/mobile/" + action, PushPolicy.url(action))
        }
        for (invalid in listOf("send","event","../admin","https://example.org/","register?x=1")) {
            assertThrows(IllegalArgumentException::class.java) { PushPolicy.url(invalid) }
        }
    }

    @Test fun systemPermissionOnceUnlessDisabledOrAlreadyGranted() {
        assertTrue(PushPolicy.shouldAsk(33,false,false,true))
        assertFalse(PushPolicy.shouldAsk(32,false,false,true))
        assertFalse(PushPolicy.shouldAsk(36,false,false,false))
        assertFalse(PushPolicy.shouldAsk(36,true,false,true))
        assertFalse(PushPolicy.shouldAsk(36,false,true,true))
    }
}
