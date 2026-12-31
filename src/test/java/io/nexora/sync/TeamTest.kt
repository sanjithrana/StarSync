package io.nexora.sync

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class TeamTest {
    @Test fun placementUsesPostCopyFraction() {
        val pool=listOf(Capacity("first",70,100),Capacity("second",130,200))
        val first=placeNext(pool,5)!!
        assertEquals("first",first.id)
        first.free-=5
        assertEquals("second",placeNext(pool,5)?.id)
        assertNull(placeNext(pool,145))
    }
    @Test fun placementRejectsUnreliableQuotas(){
        assertNull(placeNext(listOf(Capacity("unknown",90,-1),Capacity("bad",100,5)),1))
    }
    @Test fun searchCombinesImageTagsOcrAndComments(){
        assertTrue(TeamClient.rank("puppy beach 2026","IMG.jpg","Dog seaside","2026")>0)
        assertEquals(0,TeamClient.rank("puppy boat","IMG.jpg","Dog",""))
        assertTrue(TeamClient.rank("bill","bill.jpg","","")>TeamClient.rank("bill","IMG.jpg","receipt",""))
    }
    @Test fun invitationsRequirePrivateAddressesAndCompleteCredentials(){
        val token="a".repeat(64)
        assertEquals("192.168.1.2",TeamClient("SS6|192.168.1.2|43746|$token|$token").ip)
        assertThrows(IOException::class.java){TeamClient("SS6|8.8.8.8|43746|$token|$token")}
        assertThrows(IOException::class.java){TeamClient("SS6|192.168.1.2|43746|$token|bad")}
    }
}
