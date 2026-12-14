package org.overcuriousity.bitvault.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UploaderPasswordTest {
    @Test
    fun only_printable_ascii_is_accepted() {
        assertTrue(isPlainAscii("correct horse ~!@#\$%^&*()_+{}|:\"<>?`-=[]\\;',./"))
        assertFalse(isPlainAscii("Passwört"))
        assertFalse(isPlainAscii("tab\there"))
        assertFalse(isPlainAscii("line\n"))
        assertFalse(isPlainAscii("\u007f"))
        assertFalse(isPlainAscii("\uD83D")) // a lone surrogate
    }
}
