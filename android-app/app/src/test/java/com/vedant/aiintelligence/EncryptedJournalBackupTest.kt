package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class EncryptedJournalBackupTest {
    private val passphrase = "Correct-Horse-42!"

    @Test
    fun encryptedBackupRoundTripsUnicodeJournal() {
        val journal = "Project Memory — नमस्ते 🌟\nSecond line"
        val backup = EncryptedJournalBackup.encrypt(journal, passphrase.toCharArray())
        assertTrue(backup.startsWith("VAIJ1."))
        assertEquals(journal, EncryptedJournalBackup.decrypt(backup, passphrase.toCharArray()))
    }

    @Test
    fun eachBackupUsesFreshRandomSaltAndIv() {
        val first = EncryptedJournalBackup.encrypt("same journal", passphrase.toCharArray())
        val second = EncryptedJournalBackup.encrypt("same journal", passphrase.toCharArray())
        assertNotEquals(first, second)
    }

    @Test
    fun wrongPassphraseAndTamperedPayloadAreRejected() {
        val backup = EncryptedJournalBackup.encrypt("private journal", passphrase.toCharArray())
        assertThrows(Exception::class.java) {
            EncryptedJournalBackup.decrypt(backup, "Wrong-Passphrase-99".toCharArray())
        }
        val last = backup.last()
        val replacement = if (last == 'A') 'B' else 'A'
        val tampered = backup.dropLast(1) + replacement
        assertThrows(Exception::class.java) {
            EncryptedJournalBackup.decrypt(tampered, passphrase.toCharArray())
        }
    }

    @Test
    fun malformedAndUnsupportedBackupsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            EncryptedJournalBackup.decrypt("NOT-A-VAIJ-BACKUP", passphrase.toCharArray())
        }
        assertThrows(Exception::class.java) {
            EncryptedJournalBackup.decrypt("VAIJ1.%%%", passphrase.toCharArray())
        }
        assertThrows(IllegalArgumentException::class.java) {
            EncryptedJournalBackup.decrypt("VAIJ1.", passphrase.toCharArray())
        }
    }

    @Test
    fun emptyJournalAndShortPassphrasesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            EncryptedJournalBackup.encrypt("", passphrase.toCharArray())
        }
        assertThrows(IllegalArgumentException::class.java) {
            EncryptedJournalBackup.encrypt("journal", "short".toCharArray())
        }
        assertThrows(IllegalArgumentException::class.java) {
            EncryptedJournalBackup.decrypt("VAIJ1.invalid", "short".toCharArray())
        }
    }

    @Test
    fun oversizedJournalIsRejected() {
        val tooLarge = "x".repeat(1_000_001)
        assertThrows(IllegalArgumentException::class.java) {
            EncryptedJournalBackup.encrypt(tooLarge, passphrase.toCharArray())
        }
    }
}
