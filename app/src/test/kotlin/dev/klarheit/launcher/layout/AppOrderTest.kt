package dev.klarheit.launcher.layout

import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.model.AppKey
import org.junit.Test
import java.util.Locale

/** 007 contract O1–O3 and data-model `AppClass.isVendor` / `AppOrder` ranks 1–5. */
class AppOrderTest {

    private fun key(pkg: String, serial: Long = 0, cls: String = "$pkg.Main") =
        AppKey(packageName = pkg, className = cls, userSerial = serial)

    @Test
    fun `vendor prefixes include the dot and ignore case`() {
        assertThat(AppOrder.isVendor("android.autoinstalls.config.google.nexus")).isTrue()
        assertThat(AppOrder.isVendor("com.android.chrome")).isTrue()
        assertThat(AppOrder.isVendor("com.google.android.gms")).isTrue()
        assertThat(AppOrder.isVendor("com.Google.android.GoogleCamera")).isTrue()
        assertThat(AppOrder.isVendor("com.googlefan.app")).isFalse()
        assertThat(AppOrder.isVendor("com.androidx.demo")).isFalse()
        assertThat(AppOrder.isVendor("androidx.demo")).isFalse()
        assertThat(AppOrder.isVendor("com.brave.browser")).isFalse()
    }

    @Test
    fun `contract example order holds`() {
        val expected = listOf(
            key("com.google.android.calendar"),
            key("com.google.android.GoogleCamera"),
            key("com.brave.browser"),
            key("com.tpcstld.twozerogame"),
        )
        assertThat(expected.reversed().sortedWith(AppOrder.byPackage)).isEqualTo(expected)
        assertThat(expected.shuffled(java.util.Random(7)).sortedWith(AppOrder.byPackage))
            .isEqualTo(expected)
    }

    @Test
    fun `case-insensitive first then exact package name`() {
        val upper = key("com.example.Notes")
        val lower = key("com.example.notes")
        val after = key("com.example.notesplus")
        assertThat(listOf(after, lower, upper).sortedWith(AppOrder.byPackage))
            .containsExactly(upper, lower, after).inOrder()
    }

    @Test
    fun `personal profile before work profile, then class name`() {
        val workB = key("com.example.mail", serial = 10, cls = "com.example.mail.B")
        val personalB = key("com.example.mail", serial = 0, cls = "com.example.mail.B")
        val personalA = key("com.example.mail", serial = 0, cls = "com.example.mail.A")
        assertThat(listOf(workB, personalB, personalA).sortedWith(AppOrder.byPackage))
            .containsExactly(personalA, personalB, workB).inOrder()
    }

    @Test
    fun `order does not depend on the default locale`() {
        val keys = listOf(
            key("com.example.Iota"),
            key("com.example.ice"),
            key("com.google.android.Inbox"),
            key("android.ilk"),
        )
        val original = Locale.getDefault()
        val reference = keys.sortedWith(AppOrder.byPackage)
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"))
            assertThat(keys.reversed().sortedWith(AppOrder.byPackage)).isEqualTo(reference)
        } finally {
            Locale.setDefault(original)
        }
        assertThat(reference.first().packageName).isEqualTo("android.ilk")
    }

    @Test
    fun `comparator is total and consistent with equals`() {
        val a = key("com.example.a")
        assertThat(AppOrder.byPackage.compare(a, key("com.example.a"))).isEqualTo(0)
        assertThat(AppOrder.byPackage.compare(a, key("com.example.a", serial = 1))).isLessThan(0)
    }
}
