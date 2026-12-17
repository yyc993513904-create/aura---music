package com.taka.auravinyl.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class LocalMusicState(
    val bundledTracks: List<CatalogTrack> = emptyList(),
    val localTracks: List<CatalogTrack> = emptyList(),
    val folderTreeUri: String? = null,
    val folderDisplayName: String = "",
    val isScanning: Boolean = false,
    val lastError: String? = null,
)

/**
 * Lightweight bridge between Compose UI and LaunchActivity's SAF OpenDocumentTree launcher.
 */
object LocalFolderPickerBridge {
    @Volatile
    var onLaunchPicker: (() -> Unit)? = null

    @Volatile
    var onFolderPicked: ((Uri) -> Unit)? = null

    fun pickFolder(): Boolean {
        val launcher = onLaunchPicker ?: return false
        launcher.invoke()
        return true
    }
}

/**
 * Legally clean local audio repository for Aura Music:
 * 1. Bundled licensed demo tracks in `assets/demo_music/manifest.json` (`source = "Bundled"`, `asset:///`)
 * 2. User-selected local music folder via Android SAF (`ACTION_OPEN_DOCUMENT_TREE`, zero storage permissions!)
 */
object LocalMusicRepository {
    private const val TAG = "AuraLocalMusic"
    private const val PREFS_NAME = "aura_local_music"
    private const val KEY_TREE_URI = "folder_tree_uri"
    private const val MAX_TRACKS = 500
    private const val MAX_DEPTH = 2

    private val audioExtensions = setOf("mp3", "m4a", "flac", "wav", "ogg", "aac")

    private val _state = MutableStateFlow(LocalMusicState())
    val state: StateFlow<LocalMusicState> = _state.asStateFlow()

    @Volatile
    private var bundledLoaded = false

    suspend fun initAndLoad(context: Context) {
        val appCtx = context.applicationContext
        RemoteImageCache.init(appCtx)
        val bundled = loadBundledDemoTracks(appCtx)
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedUri = prefs.getString(KEY_TREE_URI, null)?.takeIf { it.isNotBlank() }
        val folderName = savedUri?.let { extractFolderLabel(Uri.parse(it)) }.orEmpty()
        _state.value = _state.value.copy(
            bundledTracks = bundled,
            folderTreeUri = savedUri,
            folderDisplayName = folderName
        )
        if (savedUri != null) {
            scanSavedFolder(appCtx, forceRefresh = false)
        }
    }

    suspend fun loadBundledDemoTracks(context: Context): List<CatalogTrack> {
        if (bundledLoaded && _state.value.bundledTracks.isNotEmpty()) {
            return _state.value.bundledTracks
        }
        return withContext(Dispatchers.IO) {
            val result = mutableListOf<CatalogTrack>()
            runCatching {
                val appCtx = context.applicationContext
                val assetFiles = appCtx.assets.list("demo_music")?.toSet().orEmpty()
                val jsonText = appCtx.assets.open("demo_music/manifest.json").bufferedReader().use { it.readText() }
                val root = JSONObject(jsonText)
                val arr = root.optJSONArray("tracks") ?: return@runCatching
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val file = obj.optString("file").trim()
                    if (file.isBlank() || file !in assetFiles) {
                        Log.w(TAG, "Skipping bundled entry missing asset file: '$file'")
                        continue
                    }
                    val id = obj.optString("id").ifBlank { "bundled_$i" }
                    val title = obj.optString("title").ifBlank { file.substringBeforeLast('.') }
                    val artist = obj.optString("artist").ifBlank { "Aura 精选" }
                    val album = obj.optString("album").ifBlank { "Aura 空间精选" }
                    val durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L)
                    val cover = obj.optString("cover").trim()
                    val coverUrl = if (cover.isNotBlank() && cover in assetFiles) {
                        "asset:///demo_music/$cover"
                    } else ""
                    result.add(
                        CatalogTrack(
                            id = id,
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = durationMs,
                            artworkUrl = coverUrl,
                            source = "Bundled",
                            localUri = "asset:///demo_music/$file"
                        )
                    )
                }
            }.onFailure { e ->
                Log.w(TAG, "loadBundledDemoTracks skipped/failed: ${e.message}")
            }
            bundledLoaded = true
            _state.value = _state.value.copy(bundledTracks = result)
            result
        }
    }

    suspend fun onTreeFolderSelected(context: Context, treeUri: Uri) {
        val appCtx = context.applicationContext
        runCatching {
            appCtx.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }.onFailure { e ->
            Log.w(TAG, "takePersistableUriPermission failed: ${e.message}")
        }
        val uriStr = treeUri.toString()
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TREE_URI, uriStr)
            .apply()
        _state.value = _state.value.copy(
            folderTreeUri = uriStr,
            folderDisplayName = extractFolderLabel(treeUri),
            lastError = null
        )
        scanSavedFolder(appCtx, forceRefresh = true)
    }

    suspend fun scanSavedFolder(context: Context, forceRefresh: Boolean = true) {
        val uriStr = _state.value.folderTreeUri ?: return
        if (!forceRefresh && _state.value.localTracks.isNotEmpty()) return
        if (_state.value.isScanning) return

        val appCtx = context.applicationContext
        _state.value = _state.value.copy(isScanning = true, lastError = null)
        withContext(Dispatchers.IO) {
            val found = mutableListOf<CatalogTrack>()
            val err = runCatching {
                val treeUri = Uri.parse(uriStr)
                val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                traverseTree(appCtx, treeUri, rootDocId, depth = 0, out = found)
            }.exceptionOrNull()

            if (err != null) {
                Log.w(TAG, "SAF scan failed", err)
                _state.value = _state.value.copy(
                    isScanning = false,
                    lastError = "读取本地文件夹失败，请重新选择"
                )
            } else {
                Log.i(TAG, "SAF scan complete: ${found.size} tracks")
                _state.value = _state.value.copy(
                    localTracks = found,
                    isScanning = false,
                    lastError = null
                )
            }
        }
    }

    private fun traverseTree(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        depth: Int,
        out: MutableList<CatalogTrack>,
    ) {
        if (depth > MAX_DEPTH || out.size >= MAX_TRACKS) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext() && out.size < MAX_TRACKS) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else continue
                val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (depth < MAX_DEPTH) {
                        traverseTree(context, treeUri, docId, depth + 1, out)
                    }
                    continue
                }
                val ext = displayName.substringAfterLast('.', "").lowercase()
                val isAudio = mime.startsWith("audio/", ignoreCase = true) || ext in audioExtensions
                if (!isAudio) continue

                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val track = extractTrackMetadata(context, docUri, displayName, out.size)
                out.add(track)
            }
        }
    }

    private fun extractTrackMetadata(
        context: Context,
        docUri: Uri,
        displayName: String,
        index: Int,
    ): CatalogTrack {
        val fallbackTitle = displayName.substringBeforeLast('.').ifBlank { "本地音轨 ${index + 1}" }
        var title = fallbackTitle
        var artist = "本地音乐"
        var album = ""
        var durationMs = 0L
        var hasEmbeddedArt = false

        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, docUri)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()?.takeIf { it.isNotBlank() }?.let { artist = it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim()?.takeIf { it.isNotBlank() }?.let { album = it }
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.takeIf { it > 0L }?.let { durationMs = it }
            hasEmbeddedArt = mmr.embeddedPicture != null
        } catch (e: Throwable) {
            Log.d(TAG, "Metadata fallback for '$displayName': ${e.message}")
        } finally {
            runCatching { mmr.release() }
        }

        val uriStr = docUri.toString()
        return CatalogTrack(
            id = "local_${uriStr.hashCode()}_$index",
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = if (hasEmbeddedArt) uriStr else "",
            source = "Local",
            localUri = uriStr
        )
    }

    private fun extractFolderLabel(treeUri: Uri): String {
        val raw = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrDefault("")
        return raw.substringAfterLast(':').substringAfterLast('/').ifBlank { "已选文件夹" }
    }
}
