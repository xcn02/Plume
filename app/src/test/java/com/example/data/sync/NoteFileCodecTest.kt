package com.example.data.sync

import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Test

class NoteFileCodecTest {
    @Test
    fun strictIndexAcceptsEmptyLegacyIndex() {
        assertEquals(emptyMap<String, PlumeIndexEntry>(), NoteFileCodec.decodeIndexStrict("""{"version":2}"""))
    }

    @Test(expected = SerializationException::class)
    fun strictIndexRejectsInterruptedWrite() {
        NoteFileCodec.decodeIndexStrict("""{"version":2,"notes":[""")
    }

    @Test(expected = IllegalStateException::class)
    fun invalidVaultFileDoesNotFallBackToPlainText() {
        NoteFileCodec.parseImportedNote("note.plume.enc", "broken vault file", null, 0)
    }
}
