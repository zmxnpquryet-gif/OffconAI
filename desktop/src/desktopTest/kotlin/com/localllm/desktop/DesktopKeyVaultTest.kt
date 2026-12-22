package com.localllm.desktop

import com.localllm.desktop.state.DesktopKeyVault
import com.localllm.shared.core.crypto.AesGcmCipher
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.Base64

class DesktopKeyVaultTest {
    @get:Rule val temp = TemporaryFolder()

    private class FakeVault : DesktopKeyVault.Credentials {
        val entries = mutableMapOf<String, String>()
        var misread = false
        override fun write(account: String, value: String) { entries[account] = value }
        override fun read(account: String): String =
            if (misread) Base64.getEncoder().encodeToString(ByteArray(32)) else entries.getValue(account)
    }

    @Test
    fun freshKeyLivesOnlyInVaultAndSurvivesReopen() {
        val vault = FakeVault()
        val dir = temp.newFolder()
        val key = DesktopKeyVault.load(dir, vault)
        assertArrayEquals(key.encoded, DesktopKeyVault.load(dir, vault).encoded)
        assertEquals(1, vault.entries.size)
        assertFalse(File(dir, "desktop.key").exists())
        assertEquals(vault.entries.keys.single(), File(dir, "desktop.keyref").readText())
        assertFalse(dir.listFiles()!!.any { it.readText().contains(vault.entries.values.single()) })
        val missing = FakeVault()
        assertThrows(NoSuchElementException::class.java) { DesktopKeyVault.load(dir, missing) }
        assertTrue(missing.entries.isEmpty())
    }

    @Test
    fun migrationPreservesExistingDataAndDeletesLegacyKeyOnlyAfterReadback() {
        val vault = FakeVault()
        val dir = temp.newFolder()
        val legacy = File(dir, "desktop.key")
        val old = AesGcmCipher.generateKey()
        legacy.writeText(Base64.getEncoder().encodeToString(old.encoded))
        val encrypted = AesGcmCipher.encrypt("saved history", old)
        vault.misread = true
        assertThrows(IllegalStateException::class.java) { DesktopKeyVault.load(dir, vault) }
        assertTrue(legacy.exists())
        assertFalse(File(dir, "desktop.keyref").exists())
        vault.misread = false
        DesktopKeyVault.load(dir, vault)
        assertFalse(legacy.exists())
        assertEquals("saved history", AesGcmCipher.decrypt(encrypted, DesktopKeyVault.load(dir, vault)))
    }

    @Test
    fun neverReplaceCorruptOrMissingKeyForExistingData() {
        val dir = temp.newFolder()
        val vault = FakeVault()
        File(dir, "conversations.db").createNewFile()
        assertThrows(IllegalStateException::class.java) { DesktopKeyVault.load(dir, vault) }
        File(dir, "desktop.key").writeText("bad key")
        assertThrows(IllegalArgumentException::class.java) { DesktopKeyVault.load(dir, vault) }
        assertTrue(vault.entries.isEmpty())
    }
}
