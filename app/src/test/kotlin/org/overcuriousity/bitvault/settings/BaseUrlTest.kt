package org.overcuriousity.bitvault.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BaseUrlTest {
    private fun ok(u: String, http: Boolean = true) = assertNotNull(u, allowedBaseUrl(u, http))
    private fun no(u: String, http: Boolean = true) = assertNull(u, allowedBaseUrl(u, http))

    @Test fun https_any_host() {
        ok("https://paste.example.com", false)
        ok("https://paste.example.com", true)
    }

    @Test fun http_needs_switch() {
        no("http://192.168.1.5", false)
        ok("http://192.168.1.5", true)
    }

    @Test fun http_private_ranges() {
        ok("http://localhost:8080")
        ok("http://127.0.0.1")
        ok("http://127.5.5.5")
        ok("http://[::1]:8080")
        ok("http://10.1.2.3")
        ok("http://172.16.0.1")
        ok("http://172.31.255.1")
        ok("http://192.168.0.1")
        ok("http://nas.local")
    }

    @Test fun http_other_refused() {
        no("http://172.15.0.1")
        no("http://172.32.0.1")
        no("http://192.169.0.1")
        no("http://11.0.0.1")
        no("http://example.com")
        no("http://localhost.example.com")
        no("http://10.0.0.1.example.com")
        no("http://notlocal")
    }

    @Test fun http_non_canonical_ipv4_refused() {
        no("http://010.0.0.1")
        no("http://0127.0.0.1")
        no("http://192.168.01.1")
        ok("http://10.0.0.1")
    }

    @Test fun bad_input() {
        no("ftp://example.com")
        no("example.com")
        no("")
        no("https://")
    }

    @Test fun normalises() {
        assertEquals("https://x.example/", allowedBaseUrl("  https://x.example/  ", false)!!.toString())
        assertEquals("https://x.example/bv", allowedBaseUrl("https://x.example/bv/", false)!!.toString())
        assertEquals("https://x.example/bv", allowedBaseUrl("https://x.example/bv", false)!!.toString())
    }
}
