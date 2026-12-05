package com.flyboybyte.cattlerecords

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpdateTest {
    private val url = "https://github.com/flyboy-byte/cattlerecords/releases/download/v1.10.0/cattle-records-1.10.0.apk"
    private fun release(tag: String = "v1.10.0", pre: Boolean = false, from: String = url) =
        """{"tag_name":"$tag","draft":false,"prerelease":$pre,"assets":[{"browser_download_url":"$from"}]}"""

    @Test fun whatsNewIsThePlainBullets() {
        assertEquals("• Calendar\n• Settings", notesFrom("Intro\n\n- **Calendar**\n- Settings\n\nRecords are kept."))
    }

    @Test fun offersOnlyANewerFullReleaseFromThisRepo() {
        assertEquals(Offer("1.10.0", url), offerFrom(release(), "1.9.0"))
        assertNull(offerFrom(release(), "1.10.0"))
        assertNull(offerFrom(release(), "2.0.0"))
        assertNull(offerFrom(release(pre = true), "1.0.0"))
        assertNull(offerFrom(release(tag = "v1.10.0-beta.1"), "1.0.0"))
        assertNull(offerFrom(release(from = "https://example.com/a.apk"), "1.0.0"))
    }
}
