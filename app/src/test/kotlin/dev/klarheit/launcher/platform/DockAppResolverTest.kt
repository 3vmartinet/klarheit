package dev.klarheit.launcher.platform

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import android.provider.MediaStore
import android.telecom.TelecomManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.klarheit.launcher.model.AppKey
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPackageManager

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class DockAppResolverTest {

    private lateinit var context: Context
    private lateinit var shadowPm: ShadowPackageManager
    private lateinit var resolver: DockAppResolver

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Application>()
        shadowPm = shadowOf(context.packageManager)
        resolver = DockAppResolver(context)
    }

    @Test
    fun `resolves system defaults in order for dialer, sms, browser and camera (O6)`() {
        val dialer = key("com.example.dialer")
        val sms = key("com.example.sms")
        val browser = key("com.example.browser")
        val camera = key("com.example.camera")
        val music = key("com.example.music")
        val other = key("com.example.other")
        val installed = listOf(other, music, camera, browser, sms, dialer)

        installed.forEach { installPackage(it.packageName) }
        shadowOf(context.getSystemService(TelecomManager::class.java))
            .setDefaultDialerPackage(dialer.packageName)
        registerDefaultActivity(
            intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            pkg = sms.packageName,
        )
        registerDefaultActivity(
            intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            pkg = browser.packageName,
        )
        registerDefaultActivity(
            intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            pkg = camera.packageName,
        )
        // 008 O6: a default music player is never chosen any more.
        registerDefaultActivity(
            intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC),
            pkg = music.packageName,
        )

        val resolved = resolver.resolvePreferredDock(installed)

        assertThat(resolved).containsExactly(dialer, sms, browser, camera).inOrder()
    }

    @Test
    fun `ignores android resolver disambiguation and falls back to installed category apps`() {
        val fallbackDialer = key("com.fallback.dialer")
        val fallbackSms = key("com.fallback.sms")
        val fallbackBrowser = key("com.fallback.browser")
        val fallbackAudio = key("com.fallback.audio")
        val fallbackCamera = key("com.fallback.camera")
        val installed = listOf(fallbackDialer, fallbackSms, fallbackBrowser, fallbackAudio, fallbackCamera)

        installed.forEach { installPackage(it.packageName) }
        installPackage("android")
        installPackage(fallbackAudio.packageName, category = ApplicationInfo.CATEGORY_AUDIO)
        // 008 O6: with no default camera, an ACTION_IMAGE_CAPTURE handler stands in.
        registerQueryActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE), fallbackCamera.packageName)

        registerDefaultActivity(
            intent = Intent(Intent.ACTION_DIAL),
            pkg = "android",
            cls = "com.android.internal.app.ResolverActivity",
            makePreferred = true,
        )
        registerQueryActivity(Intent(Intent.ACTION_DIAL), fallbackDialer.packageName)
        registerQueryActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            fallbackSms.packageName,
        )
        registerQueryActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            fallbackBrowser.packageName,
        )

        val resolved = resolver.resolvePreferredDock(installed)

        assertThat(resolved)
            .containsExactly(fallbackDialer, fallbackSms, fallbackBrowser, fallbackCamera)
            .inOrder()
    }

    @Test
    fun `a music app is never chosen for the fourth slot (O6)`() {
        val music = key("com.example.music")
        val audio = key("com.example.audio")
        val installed = listOf(music, audio)
        installed.forEach { installPackage(it.packageName) }
        installPackage(audio.packageName, category = ApplicationInfo.CATEGORY_AUDIO)
        registerDefaultActivity(
            intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC),
            pkg = music.packageName,
        )
        registerQueryActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC), music.packageName)

        assertThat(resolver.resolvePreferredDock(installed)).containsExactly(null, null, null, null)
    }

    @Test
    fun `prefers current user profile and avoids selecting the same app for two dock slots`() {
        val workMulti = AppKey("com.multi.app", "com.multi.app.MainActivity", userSerial = 10L)
        val personalMulti = AppKey("com.multi.app", "com.multi.app.MainActivity", userSerial = 0L)
        val personalBrowserOnly = AppKey("com.only.browser", "com.only.browser.MainActivity", userSerial = 0L)
        val installed = listOf(workMulti, personalMulti, personalBrowserOnly)

        installed.forEach { installPackage(it.packageName) }
        // Multi-purpose app is registered for both SMS and browser, plus browser-only fallback exists.
        registerQueryActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            personalMulti.packageName,
        )
        registerQueryActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            personalMulti.packageName,
        )
        registerQueryActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            personalBrowserOnly.packageName,
        )

        val resolved = resolver.resolvePreferredDock(installed)

        assertThat(resolved[0]).isNull()
        assertThat(resolved[1]).isEqualTo(personalMulti)
        assertThat(resolved[2]).isEqualTo(personalBrowserOnly)
        assertThat(resolved[3]).isNull()
    }

    @Test
    fun `multiple fallback packages in one category select first in installed order`() {
        val firstInstalled = key("com.browser.alpha")
        val secondInstalled = key("com.browser.beta")
        val installed = listOf(firstInstalled, secondInstalled)

        installed.forEach { installPackage(it.packageName) }
        // Register beta before alpha in PackageManager query results.
        registerQueryActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            secondInstalled.packageName,
        )
        registerQueryActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            firstInstalled.packageName,
        )

        val resolved = resolver.resolvePreferredDock(installed)

        assertThat(resolved[2]).isEqualTo(firstInstalled)
    }

    private fun key(pkg: String) = AppKey(pkg, "$pkg.MainActivity", userSerial = 0L)

    private fun installPackage(pkg: String, category: Int = ApplicationInfo.CATEGORY_UNDEFINED) {
        val appInfo = ApplicationInfo().apply {
            packageName = pkg
            this.category = category
        }
        val pkgInfo = PackageInfo().apply {
            packageName = pkg
            applicationInfo = appInfo
        }
        shadowPm.installPackage(pkgInfo)
    }

    private fun registerDefaultActivity(
        intent: Intent,
        pkg: String,
        cls: String = "$pkg.MainActivity",
        makePreferred: Boolean = false,
    ) {
        val component = ComponentName(pkg, cls)
        val activityInfo = ActivityInfo().apply {
            packageName = pkg
            name = cls
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        }
        shadowPm.addActivityIfNotPresent(component)
        shadowPm.addOrUpdateActivity(activityInfo)
        val filter = IntentFilter(intent.action).apply {
            intent.categories?.forEach(::addCategory)
            intent.data?.scheme?.let { scheme ->
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme(scheme)
            } ?: addCategory(Intent.CATEGORY_DEFAULT)
        }
        shadowPm.addIntentFilterForActivity(component, filter)
        if (makePreferred) {
            @Suppress("DEPRECATION")
            context.packageManager.addPreferredActivity(
                filter,
                IntentFilter.MATCH_CATEGORY_EMPTY,
                arrayOf(component),
                component,
            )
        }
    }

    private fun registerQueryActivity(intent: Intent, pkg: String) {
        val cls = "$pkg.MainActivity"
        val component = ComponentName(pkg, cls)
        val activityInfo = ActivityInfo().apply {
            packageName = pkg
            name = cls
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        }
        shadowPm.addActivityIfNotPresent(component)
        shadowPm.addOrUpdateActivity(activityInfo)
        val filter = IntentFilter(intent.action).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            intent.categories?.forEach(::addCategory)
            intent.data?.scheme?.let { addDataScheme(it) }
        }
        shadowPm.addIntentFilterForActivity(component, filter)
    }
}
