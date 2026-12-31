package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures.app
import dev.klarheit.launcher.LayoutFixtures.appRef
import org.junit.Test

/** 008 contract S14 and data-model `LayoutSnapshot.version` (3) / `LayoutSnapshot.safe`. */
class LayoutSnapshotSafeTest {

    private val layout = HomeLayout(
        pages = listOf(HomePage(0, mapOf(0 to appRef(0), 1 to appRef(1)))),
        safe = listOf(app(7), app(3)),
    ).validate()

    @Test
    fun `the current version is three`() {
        assertThat(LayoutSnapshot.CURRENT_VERSION).isEqualTo(3)
    }

    @Test
    fun `a v2 document decodes with an empty Safe and is marked migrated`() {
        val v2 = """{"version":2,"pages":[{"index":0,"cells":{"0":{"type":"app","app":""" +
            """{"packageName":"com.example.app0","className":"com.example.app0.MainActivity","userSerial":0}}},""" +
            """"pinnedGaps":[]}],"dock":[null,null,null,null],"folders":[],"meta":{}}"""

        val result = LayoutMigration.decode(v2)

        assertThat(result).isInstanceOf(LayoutDecodeResult.Supported::class.java)
        result as LayoutDecodeResult.Supported
        assertThat(result.migrated).isTrue()
        assertThat(result.layout.safe).isEmpty()
        assertThat(result.layout.pages.single().cells).containsExactly(0, appRef(0))
        assertThat(LayoutMigration.encode(result.layout, appVersion = "1.0")).contains("\"version\":3")
    }

    @Test
    fun `a v3 document round-trips the Safe in order`() {
        val raw = LayoutMigration.encode(layout, appVersion = "1.0")
        val result = LayoutMigration.decode(raw)

        assertThat(result).isInstanceOf(LayoutDecodeResult.Supported::class.java)
        result as LayoutDecodeResult.Supported
        assertThat(result.migrated).isFalse()
        assertThat(result.layout.safe).containsExactly(app(7), app(3)).inOrder()
        assertThat(result.layout).isEqualTo(layout)
    }

    @Test
    fun `a version four document is a newer version`() {
        val raw = LayoutMigration.encode(layout, appVersion = "1.0")
            .replace("\"version\":3", "\"version\":4")

        assertThat(LayoutMigration.decode(raw)).isInstanceOf(LayoutDecodeResult.NewerVersion::class.java)
    }
}
