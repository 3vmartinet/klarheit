package dev.klarheit.launcher.layout

import dev.klarheit.launcher.model.AppKey
import dev.klarheit.launcher.model.ItemRef
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AppKeyRecord(
    val packageName: String,
    val className: String,
    val userSerial: Long,
) {
    fun toModel(): AppKey = AppKey(packageName, className, userSerial)

    companion object {
        fun from(key: AppKey) = AppKeyRecord(key.packageName, key.className, key.userSerial)
    }
}

@Serializable
sealed interface SlotRecord {
    @Serializable
    @SerialName("app")
    data class App(val app: AppKeyRecord) : SlotRecord

    @Serializable
    @SerialName("folder")
    data class Folder(val folderId: String) : SlotRecord
}

@Serializable
data class PageRecord(
    val index: Int,
    val cells: Map<String, SlotRecord> = emptyMap(),
    val pinnedGaps: List<Int> = emptyList(),
)

@Serializable
data class FolderRecord(
    val id: String,
    val name: String,
    val pages: List<Map<String, AppKeyRecord>> = listOf(emptyMap()),
)

@Serializable
data class MetaRecord(
    val savedAtEpochMillis: Long = 0L,
    val appVersion: String = "",
)

/** The persisted document, schema v3 (008: adds [safe]). */
@Serializable
data class LayoutSnapshot(
    val version: Int = CURRENT_VERSION,
    val pages: List<PageRecord> = listOf(PageRecord(index = 0)),
    val dock: List<SlotRecord?> = List(DOCK_SLOTS) { null },
    val folders: List<FolderRecord> = emptyList(),
    val meta: MetaRecord = MetaRecord(),
    /** 008: the Safe, oldest first. v1/v2 documents have none and decode with `[]`. */
    val safe: List<AppKeyRecord> = emptyList(),
) {
    companion object {
        /**
         * 006 G8 (research §R6): v2 allows cells 16–19. 008: v3 adds the Safe. v1 and v2 decode
         * with an empty Safe (identity migration) and are saved back as v3; an older build reads
         * v3 as `NewerVersion` and keeps it.
         */
        const val CURRENT_VERSION = 3
    }
}

object SnapshotCodec {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
        explicitNulls = true
    }

    fun encode(snapshot: LayoutSnapshot): String = json.encodeToString(LayoutSnapshot.serializer(), snapshot)

    fun decode(raw: String): LayoutSnapshot = json.decodeFromString(LayoutSnapshot.serializer(), raw)

    fun toRuntime(snapshot: LayoutSnapshot): HomeLayout {
        require(snapshot.version <= LayoutSnapshot.CURRENT_VERSION) {
            "unsupported runtime version ${snapshot.version}"
        }
        val pages = snapshot.pages.map { record ->
            require(record.index >= 0) { "page index must be >= 0" }
            val cells = record.cells.map { (key, slot) ->
                val index = key.toIntOrNull() ?: error("cell key is not an integer: $key")
                index to slot.toModel()
            }.toMap()
            HomePage(
                index = record.index,
                cells = cells,
                pinnedGaps = record.pinnedGaps.toSet(),
            )
        }
        require(pages.isNotEmpty()) { "snapshot has no pages" }
        val dockSlots = snapshot.dock.map { it?.toModel() }
        return HomeLayout(
            pages = pages,
            dock = Dock(dockSlots),
            folders = snapshot.folders.associate { record ->
                record.id to Folder(
                    id = record.id,
                    name = record.name,
                    pages = record.pages.map { page ->
                        page.map { (key, app) ->
                            val index = key.toIntOrNull() ?: error("folder cell key is not an integer: $key")
                            index to app.toModel()
                        }.toMap()
                    },
                )
            },
            safe = snapshot.safe.map { it.toModel() },
        ).validate()
    }

    fun fromRuntime(
        layout: HomeLayout,
        appVersion: String,
        savedAtEpochMillis: Long,
    ): LayoutSnapshot = LayoutSnapshot(
        version = LayoutSnapshot.CURRENT_VERSION,
        pages = layout.pages.map { page ->
            PageRecord(
                index = page.index,
                cells = page.cells.map { (index, item) -> index.toString() to item.toRecord() }.toMap(),
                pinnedGaps = page.pinnedGaps.sorted(),
            )
        },
        dock = layout.dock.slots.map { it?.toRecord() },
        folders = layout.folders.values.map { folder ->
            FolderRecord(
                id = folder.id,
                name = folder.name,
                pages = folder.pages.map { page ->
                    page.map { (index, app) -> index.toString() to AppKeyRecord.from(app) }.toMap()
                },
            )
        },
        meta = MetaRecord(savedAtEpochMillis = savedAtEpochMillis, appVersion = appVersion),
        safe = layout.safe.map(AppKeyRecord::from),
    )

    private fun SlotRecord.toModel(): ItemRef = when (this) {
        is SlotRecord.App -> ItemRef.App(app.toModel())
        is SlotRecord.Folder -> ItemRef.Folder(folderId)
    }

    private fun ItemRef.toRecord(): SlotRecord = when (this) {
        is ItemRef.App -> SlotRecord.App(AppKeyRecord.from(key))
        is ItemRef.Folder -> SlotRecord.Folder(folderId)
    }
}
