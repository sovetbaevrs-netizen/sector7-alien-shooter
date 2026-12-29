package com.orbitstrike.game

import kz.interhost.ads.core.Attempt
import kz.interhost.ads.core.Policy
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PolicyTest {
    @Test fun stableBuckets() {
        for (google in listOf(0,30,50,70,100)) {
            val w=JSONObject()
            if(google>0)w.put("admob",google)
            if(google<100)w.put("yandex",100-google)
            val results=(0..99).map { Policy.weighted(w,it) }
            assertEquals(google,results.count { it=="admob" })
            assertEquals(100-google,results.count { it=="yandex" })
        }
        listOf("{foo:100}","{admob:99}","{admob:50.5,yandex:49.5}","{admob:101,yandex:-1}").forEach {
            assertTrue(runCatching{Policy.weighted(JSONObject(it),1)}.isFailure)
        }
    }
    @Test fun oneNetworkOrOff() {
        for(key in listOf("banner","rewarded","interstitial","app_open")){
            val slot=JSONObject().put("mode","admob")
            fun path()=Policy.routes(slot,"local",key,10L).first
            for (name in listOf("admob","yandex","admob")) {
                slot.put("mode",name)
                assertEquals(listOf(name),path())
            }
            slot.put("enabled",false)
            assertTrue(path().isEmpty())
            slot.put("enabled",true).put("mode","off")
            assertTrue(path().isEmpty())
        }
    }
    @Test fun capsAndRewards() {
        val cap=JSONObject()
        assertFalse(Policy.canPresent(true,0,0,200000L,cap))
        assertFalse(Policy.canPresent(false,3,0,200000L,cap))
        assertFalse(Policy.canPresent(false,1,0,100000L,cap))
        assertFalse(Policy.eligible(true,false,true,true,100,100))
        val attempt=Attempt()
        assertFalse(attempt.reward())
        assertTrue(attempt.complete(true))
        assertTrue(attempt.reward())
        assertFalse(attempt.reward())
        attempt.close()
        assertFalse(attempt.reward())
    }

    @Test fun experimentWindowAndExplicitFallback() {
        val slot = JSONObject("""{"mode":"fallback","primary":"yandex","fallback":["admob"],
          "experiments":[{"id":17,"start":10,"end":20,
          "variants":{"percent_b":100,"A":{"admob":100},"B":{"yandex":100}}}]}""")
        fun route(t: Long) = Policy.routes(slot, "test-device", "rewarded", t)
        assertEquals(listOf("yandex","admob"), route(9).first)
        assertEquals(listOf("yandex") to "17_B", route(10))
        assertEquals(route(10), route(19))
        assertEquals(route(9), route(20))
    }

    @Test fun noAdsWithoutPermissionOrActiveConfig() {
        assertTrue(Policy.eligible(true,false,true,true,101,100))
        assertFalse(Policy.eligible(false,false,true,true,101,100))
        assertFalse(Policy.eligible(true,true,true,true,101,100))
        assertFalse(Policy.eligible(true,false,false,true,101,100))
        assertFalse(Policy.eligible(true,false,true,false,101,100))
        assertFalse(Policy.eligible(true,false,true,true,100,100))
    }
}
