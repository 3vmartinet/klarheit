package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.model.AppKey
import org.junit.After
import org.junit.Test
import java.util.Locale

/** 008 contract O1–O4 and data-model `AppOrder` ranks 1–5 (name-aware comparator). */
class AppOrderNameTest {

    private val originalLocale = Locale.getDefault()

    @After
    fun restoreLocale() {
        Locale.setDefault(originalLocale)
    }

    private fun key(pkg: String, serial: Long = 0, cls: String = "$pkg.Main") =
        AppKey(packageName = pkg, className = cls, userSerial = serial)

    private fun order(labels: Map<String, String?>, locale: Locale = Locale.ENGLISH) =
        AppOrder.comparator({ labels[it.packageName] }, locale)

    @Test
    fun `vendor apps stay first and keep package order whatever their labels`() {
        val labels = mapOf(
            "com.google.android.calendar" to "Zeta",
            "com.android.chrome" to "Alpha",
            "com.brave.browser" to "Aardvark",
        )
        val sorted = listOf(key("com.brave.browser"), key("com.google.android.calendar"), key("com.android.chrome"))
            .sortedWith(order(labels))
        assertThat(sorted.map { it.packageName }).containsExactly(
            "com.android.chrome",
            "com.google.android.calendar",
            "com.brave.browser",
        ).inOrder()
    }

    @Test
    fun `Brave sorts before Zoom by label (O2)`() {
        val labels = mapOf("us.zoom.videomeetings" to "Zoom", "com.brave.browser" to "Brave")
        val sorted = listOf(key("us.zoom.videomeetings"), key("com.brave.browser")).sortedWith(order(labels))
        assertThat(sorted.map { it.packageName }).containsExactly("com.brave.browser", "us.zoom.videomeetings").inOrder()
    }

    @Test
    fun `labels beat package order for non-vendor apps`() {
        val labels = mapOf("a.alpha" to "Zebra", "z.zulu" to "Apple")
        val sorted = listOf(key("a.alpha"), key("z.zulu")).sortedWith(order(labels))
        assertThat(sorted.map { it.packageName }).containsExactly("z.zulu", "a.alpha").inOrder()
    }

    @Test
    fun `French collation ignores case and keeps accent order, then package name (O3)`() {
        val labels = mapOf(
            "p.c" to "éclair",
            "p.b" to "Eclipse",
            "p.a" to "eclipse",
            "p.d" to "Eclair",
        )
        val sorted = listOf(key("p.c"), key("p.b"), key("p.a"), key("p.d"))
            .sortedWith(order(labels, Locale.FRENCH))
        // "Eclair" < "éclair" (accent is a secondary difference); "eclipse" == "Eclipse" at
        // SECONDARY strength, so the package name decides: p.a before p.b.
        assertThat(sorted.map { it.packageName }).containsExactly("p.d", "p.c", "p.a", "p.b").inOrder()
    }

    @Test
    fun `a missing label uses the package name (O4)`() {
        val labels = mapOf("com.mmm.app" to "Middle", "com.zzz.nolabel" to null, "com.aaa.nolabel" to null)
        val sorted = listOf(key("com.zzz.nolabel"), key("com.mmm.app"), key("com.aaa.nolabel"))
            .sortedWith(order(labels))
        // "com.aaa.nolabel" < "com.zzz.nolabel" < "Middle" ("c" < "m").
        assertThat(sorted.map { it.packageName })
            .containsExactly("com.aaa.nolabel", "com.zzz.nolabel", "com.mmm.app").inOrder()
    }

    @Test
    fun `equal labels fall back to package, user serial, then class name`() {
        val labels = mapOf("b.pkg" to "Same", "a.pkg" to "Same")
        val work = key("a.pkg", serial = 10)
        val personal = key("a.pkg")
        val secondClass = key("a.pkg", cls = "a.pkg.Second")
        val other = key("b.pkg")
        val sorted = listOf(other, work, secondClass, personal).sortedWith(order(labels))
        assertThat(sorted).containsExactly(personal, secondClass, work, other).inOrder()
    }

    @Test
    fun `vendor ranks do not change under a Turkish default locale`() {
        val keys = listOf(key("com.Google.Idea"), key("com.google.ink"), key("com.android.IMS"))
        val reference = keys.sortedWith(order(emptyMap()))
        Locale.setDefault(Locale.forLanguageTag("tr"))
        assertThat(keys.reversed().sortedWith(order(emptyMap()))).isEqualTo(reference)
    }

    @Test
    fun `byPackage keeps the 007 order`() {
        val expected = listOf(key("com.google.android.calendar"), key("com.brave.browser"), key("us.zoom.videomeetings"))
        assertThat(expected.reversed().sortedWith(AppOrder.byPackage)).isEqualTo(expected)
    }
}
