package dev.klarheit.launcher.layout

import dev.klarheit.launcher.model.AppKey
import java.text.Collator
import java.util.Locale

/**
 * Vendor-first app order (007 data-model `AppClass`, 008 data-model `AppOrder`).
 *
 * Vendor apps (Android, Google and GMS packages) always come first, by package name.
 * [byPackage] (007) sorts the other apps by package name too; [comparator] (008 FR-004) sorts
 * them by label with the phone locale's collation.
 */
object AppOrder {

    private val VENDOR_PREFIXES = listOf("android.", "com.android.", "com.google.")

    fun isVendor(packageName: String): Boolean {
        val lower = packageName.lowercase(Locale.ROOT)
        return VENDOR_PREFIXES.any { lower.startsWith(it) }
    }

    /** 007 order: package name ignoring case, then exact package, user serial, class name. */
    val byPackage: Comparator<AppKey> = compareBy<AppKey> { !isVendor(it.packageName) }
        .thenBy { it.packageName.lowercase(Locale.ROOT) }
        .thenBy { it.packageName }
        .thenBy { it.userSerial }
        .thenBy { it.className }

    /**
     * 008 data-model `AppOrder` ranks 1–5: vendor apps first by package name; the other apps by
     * [labelOf] (the package name when it is null) under a SECONDARY-strength [Collator] for
     * [locale], then package name, then user serial, then class name.
     */
    fun comparator(labelOf: (AppKey) -> String?, locale: Locale): Comparator<AppKey> {
        val collator = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
        return Comparator { a, b ->
            val aVendor = isVendor(a.packageName)
            val bVendor = isVendor(b.packageName)
            if (aVendor != bVendor) return@Comparator if (aVendor) -1 else 1
            if (!aVendor) {
                val byLabel = synchronized(collator) {
                    collator.compare(labelOf(a) ?: a.packageName, labelOf(b) ?: b.packageName)
                }
                if (byLabel != 0) return@Comparator byLabel
            }
            byPackage.compare(a, b)
        }
    }
}
