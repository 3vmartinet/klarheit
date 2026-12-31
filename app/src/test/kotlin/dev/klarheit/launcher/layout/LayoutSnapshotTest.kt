package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.model.ItemRef
import org.junit.Test
import java.nio.charset.StandardCharsets

class LayoutSnapshotTest {

    private val layout = LayoutFixtures.layout(
        pages = listOf(
            LayoutFixtures.page(
                0,
                0 to LayoutFixtures.appRef(0),
                1 to ItemRef.Folder("folder-1"),
                gaps = setOf(4),
            ),
            LayoutFixtures.page(1, 0 to LayoutFixtures.appRef(2)),
        ),
        dock = LayoutFixtures.dock(LayoutFixtures.appRef(3), null, LayoutFixtures.appRef(4), null),
        folders = mapOf(
            "folder-1" to LayoutFixtures.folder(
                id = "folder-1",
                name = "Work",
                apps = listOf(LayoutFixtures.app(5), LayoutFixtures.app(6)),
            ),
        ),
    )

    @Test
    fun `snapshot round-trips without losing decisions`() {
        val raw = LayoutMigration.encode(layout, appVersion = "1.0")

        val decoded = LayoutMigration.decodeSupported(raw)

        assertThat(decoded).isEqualTo(layout)
    }

    @Test
    fun `unknown keys are ignored for forward compatibility`() {
        val raw = LayoutMigration.encode(layout, appVersion = "1.0")
        val withUnknown = raw.dropLast(1) + ",\"futureField\":{\"a\":1}}"

        val decoded = LayoutMigration.decodeSupported(withUnknown)

        assertThat(decoded).isEqualTo(layout)
    }

    /** 006 T030 (G8, research §R6): a v1 document keeps every (page, cell) and is migrated. */
    @Test
    fun `a version one document decodes unchanged and is marked migrated`() {
        val raw = LayoutMigration.encode(layout, appVersion = "1.0")
            .replace("\"version\":${LayoutSnapshot.CURRENT_VERSION}", "\"version\":1")

        val result = LayoutMigration.decode(raw)

        assertThat(LayoutSnapshot.CURRENT_VERSION).isEqualTo(3)
        assertThat(result).isInstanceOf(LayoutDecodeResult.Supported::class.java)
        assertThat((result as LayoutDecodeResult.Supported).migrated).isTrue()
        assertThat(result.layout).isEqualTo(layout)
        assertThat(LayoutMigration.encode(result.layout, appVersion = "1.0")).contains("\"version\":3")
    }

    /** 006 T030: cells and pinned gaps 16–19 (row 5) are valid. */
    @Test
    fun `cells and pinned gaps sixteen to nineteen are accepted`() {
        val snapshot = LayoutSnapshot(
            pages = listOf(
                PageRecord(
                    index = 0,
                    cells = (16..19).associate { it.toString() to SlotRecord.App(AppKeyRecord.from(LayoutFixtures.app(it))) },
                    pinnedGaps = listOf(15),
                ),
            ),
        )
        val result = LayoutMigration.decode(SnapshotCodec.encode(snapshot))

        assertThat(result).isInstanceOf(LayoutDecodeResult.Supported::class.java)
        assertThat((result as LayoutDecodeResult.Supported).layout.pages.single().cells.keys)
            .containsExactly(16, 17, 18, 19)
    }

    /** 006 T030: a v3 document (a newer build) is kept read-only. */
    @Test
    fun `a document newer than the current version is a newer version`() {
        val raw = LayoutMigration.encode(layout, appVersion = "1.0")
            .replace("\"version\":${LayoutSnapshot.CURRENT_VERSION}", "\"version\":${LayoutSnapshot.CURRENT_VERSION + 1}")

        assertThat(LayoutMigration.decode(raw)).isInstanceOf(LayoutDecodeResult.NewerVersion::class.java)
    }

    /** 006 T030: initialise and a sorted insert (007) pack 20 per page. */
    @Test
    fun `initialise and append fill twenty cells per page`() {
        val initial = LayoutEngine.initialise(LayoutFixtures.apps(24))
        assertThat(initial.pages.single().cells).hasSize(20)
        val appended = LayoutEngine.insertSorted(initial, LayoutFixtures.app(24))
        assertThat(appended.pages.map { it.cells.size }).containsExactly(20, 1).inOrder()
    }

    @Test
    fun `corrupt json is reported instead of throwing`() {
        val result = LayoutMigration.decode("{ definitely not json")

        assertThat(result).isInstanceOf(LayoutDecodeResult.Corrupt::class.java)
    }

    @Test
    fun `a newer document version is kept read-only`() {
        val raw = LayoutMigration.encode(layout, appVersion = "1.0")
            .replace("\"version\":${LayoutSnapshot.CURRENT_VERSION}", "\"version\":99")

        val result = LayoutMigration.decode(raw)

        assertThat(result).isInstanceOf(LayoutDecodeResult.NewerVersion::class.java)
        assertThat((result as LayoutDecodeResult.NewerVersion).raw).isEqualTo(raw)
    }

    @Test
    fun `an older document migrates forward`() {
        val raw = LayoutMigration.encode(layout, appVersion = "1.0")
            .replace("\"version\":${LayoutSnapshot.CURRENT_VERSION}", "\"version\":0")

        val result = LayoutMigration.decode(raw)

        assertThat(result).isInstanceOf(LayoutDecodeResult.Supported::class.java)
        assertThat((result as LayoutDecodeResult.Supported).migrated).isTrue()
        assertThat(result.layout).isEqualTo(layout)
    }

    @Test
    fun `a hundred apps stay under the sixty-four kilobyte budget and span five twenty-cell pages`() {
        val big = LayoutEngine.initialise(LayoutFixtures.apps(100))
        val raw = LayoutMigration.encode(big, appVersion = "1.0")

        assertThat(big.dock.slots.filterNotNull()).hasSize(4)
        assertThat(big.pages.map { it.cells.size }).containsExactly(20, 20, 20, 20, 16).inOrder()
        assertThat(raw.toByteArray(StandardCharsets.UTF_8).size).isLessThan(64 * 1024)
        assertThat(LayoutMigration.decodeSupported(raw)).isEqualTo(big)
    }

    @Test
    fun `cell index twenty or greater is rejected as corrupt`() {
        val invalid = LayoutSnapshot(
            pages = listOf(
                PageRecord(
                    index = 0,
                    cells = mapOf("20" to SlotRecord.App(AppKeyRecord.from(LayoutFixtures.app(0)))),
                ),
            ),
        )
        val raw = SnapshotCodec.encode(invalid)

        assertThat(LayoutMigration.decode(raw)).isInstanceOf(LayoutDecodeResult.Corrupt::class.java)
    }

    @Test
    fun `pinned gap index twenty or greater is rejected as corrupt`() {
        val invalid = LayoutSnapshot(
            pages = listOf(PageRecord(index = 0, pinnedGaps = listOf(20))),
        )
        val raw = SnapshotCodec.encode(invalid)

        assertThat(LayoutMigration.decode(raw)).isInstanceOf(LayoutDecodeResult.Corrupt::class.java)
    }

    @Test
    fun `empty or non-contiguous pages are rejected as corrupt`() {
        val emptyPages = SnapshotCodec.encode(LayoutSnapshot(pages = emptyList()))
        assertThat(LayoutMigration.decode(emptyPages)).isInstanceOf(LayoutDecodeResult.Corrupt::class.java)

        val nonContiguous = SnapshotCodec.encode(
            LayoutSnapshot(pages = listOf(PageRecord(index = 0), PageRecord(index = 2))),
        )
        assertThat(LayoutMigration.decode(nonContiguous)).isInstanceOf(LayoutDecodeResult.Corrupt::class.java)
    }
}
