package com.example.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class FileReconciliationTest {
    @Test
    fun onlyRemoteChanged() {
        assertEquals(FileAction.PULL, reconcileFile("local", "edit", "local", "remote", false, false))
    }

    @Test
    fun onlyLocalChanged() {
        assertEquals(FileAction.PUSH, reconcileFile("edit", "remote", "local", "remote", false, false))
    }

    @Test
    fun bothChangedDifferently() {
        assertEquals(FileAction.CONFLICT, reconcileFile("edit1", "edit2", "local", "remote", false, false))
    }

    @Test
    fun noChangesAfterImport() {
        assertEquals(FileAction.RECORD, reconcileFile("local", "remote", "local", "remote", false, false))
    }

    @Test
    fun samePayloadAfterInterruptedWrite() {
        assertEquals(FileAction.RECORD, reconcileFile("local", "created", null, null, true, false))
    }

    @Test
    fun differentLegacyPayloadWithPendingLocalEdit() {
        assertEquals(FileAction.CONFLICT, reconcileFile("local", "remote", null, null, false, false))
    }

    @Test
    fun sha256UsesUtf8Bytes() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            contentHash("abc")
        )
    }
}
