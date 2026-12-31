package io.nexora.sync
import org.junit.Assert.*
import org.junit.Test

class RemoteConfigTest {
    @Test fun importsOnlySupportedOptions() {
        val accounts = parseRemotes("""
            [photos]
            type = drive
            token = abc==
            token_url = unsafe
            [work]
            type = onedrive
            drive_id = abc
            drive_type = personal
            token = bar
            [cloud]
            type = dropbox
            token = foo
            [other]
            type = local
        """.trimIndent())
        assertEquals(3, accounts.size)
        assertEquals("abc==", accounts.first().options["token"])
        assertFalse(accounts.first().options.containsKey("token_url"))
    }
    @Test fun rejectsEncryptedAndIncomplete() {
        for (text in listOf("RCLONE_ENCRYPT_V0:", "[a]\ntype = drive", "[b]\ntype = onedrive\ntoken = x")) {
            assertThrows(IllegalArgumentException::class.java) { parseRemotes(text) }
        }
    }
}
