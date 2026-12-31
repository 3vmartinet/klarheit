package dev.klarheit.launcher.layout

import androidx.annotation.VisibleForTesting

/** Result of decoding the persisted document. */
sealed interface LayoutDecodeResult {
    data class Supported(val layout: HomeLayout, val migrated: Boolean) : LayoutDecodeResult

    data class NewerVersion(val raw: String) : LayoutDecodeResult

    data class Corrupt(val raw: String, val message: String) : LayoutDecodeResult

    data object Empty : LayoutDecodeResult
}

object LayoutMigration {
    const val TAG = "KlarheitLayout"

    fun decode(raw: String?): LayoutDecodeResult {
        if (raw.isNullOrBlank()) return LayoutDecodeResult.Empty
        val snapshot = try {
            SnapshotCodec.decode(raw)
        } catch (error: Exception) {
            return LayoutDecodeResult.Corrupt(raw, error.message ?: error::class.java.simpleName)
        }
        if (snapshot.version > LayoutSnapshot.CURRENT_VERSION) {
            return LayoutDecodeResult.NewerVersion(raw)
        }
        return try {
            val layout = SnapshotCodec.toRuntime(snapshot)
            LayoutDecodeResult.Supported(
                layout = layout,
                migrated = snapshot.version < LayoutSnapshot.CURRENT_VERSION,
            )
        } catch (error: Exception) {
            LayoutDecodeResult.Corrupt(raw, error.message ?: error::class.java.simpleName)
        }
    }

    fun encode(
        layout: HomeLayout,
        appVersion: String,
        savedAtEpochMillis: Long = System.currentTimeMillis(),
    ): String = SnapshotCodec.encode(
        SnapshotCodec.fromRuntime(layout.validate(), appVersion, savedAtEpochMillis),
    )

    @VisibleForTesting
    fun decodeSupported(raw: String): HomeLayout? =
        (decode(raw) as? LayoutDecodeResult.Supported)?.layout
}
