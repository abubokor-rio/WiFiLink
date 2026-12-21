package com.wifilink.app.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrInspectorTest {

    private fun usable(raw: String?): NetworkSpec {
        val result = QrInspector.inspect(raw)
        assertTrue("Expected Usable but was $result", result is QrFind.Usable)
        return (result as QrFind.Usable).spec
    }

    private fun damaged(raw: String?): QrFind.Issue {
        val result = QrInspector.inspect(raw)
        assertTrue("Expected Damaged but was $result", result is QrFind.Damaged)
        return (result as QrFind.Damaged).issue
    }

    private fun unsupported(raw: String?): QrFind.Kind {
        val result = QrInspector.inspect(raw)
        assertTrue("Expected Unsupported but was $result", result is QrFind.Unsupported)
        return (result as QrFind.Unsupported).kind
    }

    @Test
    fun readsWpa2Network() {
        val spec = usable("WIFI:T:WPA;S:Home Net;P:secret123;H:true;;")
        assertEquals("Home Net", spec.name)
        assertEquals("secret123", spec.secret)
        assertEquals(Protection.WPA2, spec.protection)
        assertTrue(spec.concealed)
    }

    @Test
    fun readsWpa2AndWpa3Types() {
        assertEquals(Protection.WPA2, usable("WIFI:T:WPA2;S:A;P:password1;;").protection)
        assertEquals(Protection.WPA3, usable("WIFI:T:WPA3;S:A;P:password1;;").protection)
        assertEquals(Protection.WPA3, usable("WIFI:T:SAE;S:A;P:abc;;").protection)
    }

    @Test
    fun readsOpenNetworkAndIgnoresPasswordField() {
        val spec = usable("WIFI:T:nopass;S:Guest;P:ignored;H:false;;")
        assertEquals(Protection.NONE, spec.protection)
        assertNull(spec.secret)
    }

    @Test
    fun missingTypeIsOpenWithoutPassword() {
        val spec = usable("WIFI:S:Guest;;")
        assertEquals(Protection.NONE, spec.protection)
        assertNull(spec.secret)
    }

    @Test
    fun missingTypeWithPasswordIsTreatedAsWpa2() {
        val spec = usable("WIFI:S:Legacy;P:password1;;")
        assertEquals(Protection.WPA2, spec.protection)
        assertEquals("password1", spec.secret)
    }

    @Test
    fun hiddenFlagIsCaseInsensitive() {
        assertTrue(usable("WIFI:T:WPA;S:A;P:password1;H:TRUE;;").concealed)
        assertTrue(!usable("WIFI:T:WPA;S:A;P:password1;H:false;;").concealed)
    }

    @Test
    fun unescapesSpecialCharacters() {
        val spec = usable("""WIFI:T:WPA;S:My\;Net\\1;P:pa\:ss\"word;H:false;;""")
        assertEquals("My;Net\\1", spec.name)
        assertEquals("pa:ss\"word", spec.secret)
    }

    @Test
    fun stripsSurroundingQuotes() {
        val spec = usable("""WIFI:T:WPA;S:"Cafe";P:"12345678";;""")
        assertEquals("Cafe", spec.name)
        assertEquals("12345678", spec.secret)
    }

    @Test
    fun toleratesMissingFinalSemicolonAndTrailingWhitespace() {
        val spec = usable("  WIFI:T:WPA;S:Home;P:password1 \n")
        assertEquals("Home", spec.name)
        assertEquals("password1", spec.secret)
    }

    @Test
    fun nameLimitIsMeasuredInUtf8Bytes() {
        assertEquals("a".repeat(32), usable("WIFI:T:WPA;S:${"a".repeat(32)};P:password1;;").name)
        assertEquals(QrFind.Issue.NAME_TOO_LONG, damaged("WIFI:T:WPA;S:${"a".repeat(33)};P:password1;;"))
        // 16 x 2-byte characters = 32 bytes (allowed); 17 = 34 bytes (too long).
        assertEquals("é".repeat(16), usable("WIFI:T:WPA;S:${"é".repeat(16)};P:password1;;").name)
        assertEquals(QrFind.Issue.NAME_TOO_LONG, damaged("WIFI:T:WPA;S:${"é".repeat(17)};P:password1;;"))
    }

    @Test
    fun validatesPasswords() {
        assertEquals(QrFind.Issue.NO_SECRET, damaged("WIFI:T:WPA;S:Home;;"))
        assertEquals(QrFind.Issue.SECRET_TOO_SHORT, damaged("WIFI:T:WPA;S:Home;P:1234567;;"))
        assertEquals(QrFind.Issue.SECRET_TOO_LONG, damaged("WIFI:T:WPA;S:Home;P:${"a".repeat(64)};;"))
        assertEquals(QrFind.Issue.SECRET_TOO_LONG, damaged("WIFI:T:WPA3;S:Home;P:${"é".repeat(32)};;"))
        assertEquals(Protection.WPA2, usable("WIFI:T:WPA;S:Home;P:${"a".repeat(63)};;").protection)
    }

    @Test
    fun rejectsWepAndEnterprise() {
        assertEquals(QrFind.Kind.WEP, unsupported("WIFI:T:WEP;S:Old;P:password1;;"))
        assertEquals(QrFind.Kind.ENTERPRISE, unsupported("WIFI:T:WPA2-EAP;S:Work;P:password1;;"))
    }

    @Test
    fun rejectsUnknownType() {
        assertEquals(QrFind.Kind.UNKNOWN, unsupported("WIFI:T:MAGIC;S:Home;P:password1;;"))
    }

    @Test
    fun rejectsBrokenOrNonWifiPayloads() {
        assertEquals(QrFind.Issue.NOT_WIFI, damaged("https://example.com"))
        assertEquals(QrFind.Issue.NOT_WIFI, damaged(null))
        assertEquals(QrFind.Issue.NOT_WIFI, damaged("   "))
        assertEquals(QrFind.Issue.BROKEN, damaged("WIFI:garbage;S:Home;;"))
        assertEquals(QrFind.Issue.BROKEN, damaged("WIFI:T:WPA;S:Home;P:password1\\"))
        assertEquals(QrFind.Issue.NO_NAME, damaged("WIFI:T:WPA;P:password1;;"))
    }
}
