package dev.klarheit.launcher.ui.home

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.LayoutFixtures
import dev.klarheit.launcher.layout.HomeLayout
import dev.klarheit.launcher.layout.LayoutEngine
import dev.klarheit.launcher.model.ItemRef
import org.junit.Test

/** 008 contract R1–R3 (006 research §R2 validity rule): the pure `decideReturn`, Bounce or None. */
class ReturnAnimationDecisionTest {

    private val a = LayoutFixtures.app(0)
    private val b = LayoutFixtures.app(1)
    private val c = LayoutFixtures.app(2)
    private val window = IntSize(1080, 2424)
    private val bounds = IntRect(40, 250, 230, 440)
    private val color = 0xFF3366CC.toInt()
    private val now = 10_000_000L

    /** Page 0: a at cell 0, folder "f" (b, c) at cell 1. Page 1: app 9. Dock slot 0: app 5. */
    private val layout: HomeLayout = LayoutFixtures.layout(
        pages = listOf(
            LayoutFixtures.page(0, 0 to ItemRef.App(a), 1 to ItemRef.Folder("f")),
            LayoutFixtures.page(1, 0 to LayoutFixtures.appRef(9)),
        ),
        dock = LayoutFixtures.dock(LayoutFixtures.appRef(5)),
        folders = mapOf("f" to LayoutFixtures.folder("f", apps = listOf(b, c))),
    )

    private fun record(
        app: dev.klarheit.launcher.model.AppKey = a,
        origin: LaunchOrigin = LaunchOrigin.Page(0, 0),
        at: Long = now - 1_000,
        size: IntSize = window,
        stale: Boolean = false,
    ) = LaunchRecord(
        app = app,
        origin = origin,
        iconBoundsInWindow = bounds,
        iconColor = color,
        launchedAtElapsedMs = at,
        windowSizePx = size,
        boundsStale = stale,
    )

    private fun decide(
        record: LaunchRecord?,
        layout: HomeLayout = this.layout,
        currentPage: Int = 0,
        openFolderId: String? = null,
        openFolderPage: Int = 0,
        size: IntSize = window,
    ) = decideReturn(record, layout, currentPage, openFolderId, openFolderPage, size, now)

    @Test
    fun `same page bounces the icon at its origin (R1)`() {
        assertThat(decide(record())).isEqualTo(ReturnAnimation.Bounce(LaunchOrigin.Page(0, 0), a))
    }

    @Test
    fun `another page shown gives none (R3)`() {
        assertThat(decide(record(), currentPage = 1)).isEqualTo(ReturnAnimation.None)
    }

    @Test
    fun `a moved or removed app gives none (R3)`() {
        val moved = LayoutEngine.moveWithinPage(layout, 0, 0, 5)
        assertThat(decide(record(), layout = moved)).isEqualTo(ReturnAnimation.None)

        val removed = LayoutEngine.removeApp(layout, a)
        assertThat(decide(record(), layout = removed)).isEqualTo(ReturnAnimation.None)
    }

    @Test
    fun `dock origin bounces the dock icon on any page (R2)`() {
        val dock = record(app = LayoutFixtures.app(5), origin = LaunchOrigin.Dock(0))
        assertThat(decide(dock, currentPage = 1))
            .isEqualTo(ReturnAnimation.Bounce(LaunchOrigin.Dock(0), LayoutFixtures.app(5)))
    }

    @Test
    fun `folder origin with the folder still open on that page bounces the app in the folder (R2)`() {
        val origin = LaunchOrigin.InFolder("f", 0, 1)
        assertThat(decide(record(app = c, origin = origin), openFolderId = "f"))
            .isEqualTo(ReturnAnimation.Bounce(origin, c))
    }

    @Test
    fun `folder closed, on another folder page or deleted gives none (R3)`() {
        val inFolder = record(app = c, origin = LaunchOrigin.InFolder("f", 0, 1))
        assertThat(decide(inFolder, openFolderId = null)).isEqualTo(ReturnAnimation.None)
        assertThat(decide(inFolder, openFolderId = "f", openFolderPage = 1)).isEqualTo(ReturnAnimation.None)

        val deleted = LayoutEngine.dissolveFolder(layout, "f")
        assertThat(decide(inFolder, layout = deleted, openFolderId = "f")).isEqualTo(ReturnAnimation.None)
    }

    @Test
    fun `a record older than 30 minutes gives none (R3)`() {
        val old = record(at = now - 30 * 60_000L - 1)
        assertThat(decide(old)).isEqualTo(ReturnAnimation.None)
        val edge = record(at = now - 30 * 60_000L)
        assertThat(decide(edge)).isEqualTo(ReturnAnimation.Bounce(LaunchOrigin.Page(0, 0), a))
    }

    @Test
    fun `no record shows nothing`() {
        assertThat(decide(null)).isEqualTo(ReturnAnimation.None)
    }

    @Test
    fun `an unrelated layout change still bounces`() {
        val installed = LayoutEngine.insertSorted(layout, LayoutFixtures.app(30))
        assertThat(installed.revision).isNotEqualTo(layout.revision)
        assertThat(decide(record(), layout = installed)).isEqualTo(ReturnAnimation.Bounce(LaunchOrigin.Page(0, 0), a))
    }

    @Test
    fun `stale bounds or another window size gives none (R3)`() {
        assertThat(decide(record(stale = true))).isEqualTo(ReturnAnimation.None)
        assertThat(decide(record(), size = IntSize(2424, 1080))).isEqualTo(ReturnAnimation.None)
    }

    @Test
    fun `a launch from the Safe gives none (R3)`() {
        assertThat(decide(record(origin = LaunchOrigin.InSafe))).isEqualTo(ReturnAnimation.None)
    }
}
