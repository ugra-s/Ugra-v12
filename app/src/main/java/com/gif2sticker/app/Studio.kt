package com.gif2sticker.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException
import java.util.UUID

internal data class Clip(val source: File, val preview: File, val duration: Float, val audio: Boolean)
internal data class Pack(val dir: File, val title: String, val stickers: List<File>) {
    val ready get() = stickers.size in 3..30
}
internal data class Proof(val source: File, val spec: EditSpec, val image: File, val audio: File?)
internal data class Notice(val text: String, val error: Boolean = false, val saved: Boolean = false)

/** Only publish completed snapshots. No Activity, mutable download queue or decoder crosses rotation. */
internal class Studio(private val app: Application) : AndroidViewModel(app) {
    // Keep the original Activity preference file and provider layout for in-place upgrades.
    private val prefs = app.getSharedPreferences("MainActivity", 0)
    private val root = File(app.cacheDir, "studio").apply { mkdirs() }
    private val storage = PackStore(app)
    var packs by mutableStateOf(emptyList<Pack>())
        private set
    var active by mutableStateOf(prefs.getString("targetPack", "").orEmpty())
        private set
    var clips by mutableStateOf(emptyList<Clip>())
        private set
    var index by mutableIntStateOf(0)
        private set
    val clip get() = clips.getOrNull(index)
    var proof by mutableStateOf<Proof?>(null)
        private set
    var busy by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<Notice?>(null, neverEqualPolicy())
    var openEditor by mutableStateOf(false)
    private var task: Job? = null

    init {
        val interrupted = prefs.getBoolean("working", false)
        work("Opening…") {
            val dir = File(root, prefs.getString("session", "missing")!!)
            val recovered = withContext(Dispatchers.IO) {
                root.listFiles()?.filter { it != dir }?.forEach { it.deleteRecursively() }
                dir.listFiles().orEmpty().filter { it.extension == "mp4" }.sortedBy { it.name }
                    .mapNotNull { runCatching { inspect(it) }.getOrNull() }
            }
            clips = recovered
            index = prefs.getInt("selected", 0).coerceIn(0, recovered.lastIndex.coerceAtLeast(0))
            if (interrupted) notice = Notice("Work was interrupted. Check your library before retrying.", true)
        }
    }

    private fun work(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        notice = null
        prefs.edit().putBoolean("working", true).apply()
        task = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                notice = Notice("Stopped. Completed stickers remain in your library.")
                throw e
            } catch (e: Exception) {
                notice = Notice(problem(e), true)
            } finally {
                withContext(NonCancellable) {
                    packs = withContext(Dispatchers.IO) { storage.list() }
                    if (packs.none { it.dir.name == active }) activate(packs.lastOrNull())
                    prefs.edit().remove("working").apply()
                    busy = null
                }
            }
        }
    }

    fun cancel() { task?.cancel() }

    fun activate(pack: Pack?) {
        active = pack?.dir?.name.orEmpty()
        prefs.edit().putString("targetPack", active).apply()
    }

    fun select(i: Int) {
        if (busy != null || i !in clips.indices) return
        index = i
        prefs.edit().putInt("selected", i).apply()
    }

    fun load(uri: Uri? = null, link: String = "") = work(if (uri == null) "Finding clips…" else "Opening file…") {
        val folder = File(root, UUID.randomUUID().toString())
        val post = PostImport(folder)
        val count = runInterruptible(Dispatchers.IO) {
            if (!folder.mkdirs()) throw IOException("Check available device storage.")
            if (uri == null) {
                post.fetch(link)
                post.mediaItems.size
            } else {
                val source = post.mediaFile(0, ".mp4")
                val input = app.contentResolver.openInputStream(uri) ?: throw IOException("Choose the file again.")
                input.use { stream -> source.outputStream().use { PostImport.copy(stream, it, 100_000_000) } }
                PostImport.validateLocal(source)
                1
            }
        }
        val next = mutableListOf<Clip>()
        var issue = "No playable media."
        for (i in 0 until count) {
            busy = if (count > 1) "Opening clip ${i + 1} of $count…" else "Preparing preview…"
            try {
                next += runInterruptible(Dispatchers.IO) {
                    inspect(if (uri != null) post.mediaFile(i, ".mp4") else post.ensureMedia(i))
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { issue = problem(e) }
        }
        if (next.isEmpty()) throw IOException(issue)
        val old = clip?.source?.parentFile
        clips = next
        index = 0
        proof = null
        prefs.edit().putString("session", folder.name).putInt("selected", 0).apply()
        openEditor = next.size == 1
        if (count > next.size) notice = Notice("Opened ${next.size} of $count clips. $issue", true)
        withContext(Dispatchers.IO) { old?.deleteRecursively() }
    }

    @Suppress("DEPRECATION")
    private fun inspect(source: File): Clip {
        val gif = PostImport.isGif(source)
        val duration = if (gif) {
            val info = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(source.path, info)
            if (info.outWidth.toLong() * info.outHeight !in 1..16_000_000L) throw IOException("GIF dimensions are unsupported.")
            android.graphics.Movie.decodeFile(source.path)?.duration()?.toLong()
        } else MediaMetadataRetriever().use {
            it.setDataSource(source.path)
            it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        }
        if (duration == null || duration !in 300L..86_400_000L) throw IOException("Choose an animated GIF or MP4 at least 0.3 seconds long.")
        val preview = File(source.parentFile, source.nameWithoutExtension + ".webp")
        if (!preview.isFile) {
            val temp = File(source.parentFile, "incoming.webp")
            val cmd = StickerRenderer.command(app, source)
            cmd.addAll(listOf("-map","0:v:0","-an","-t","9.8","-vf",
                "fps=10,scale=384:384:force_original_aspect_ratio=decrease:force_divisible_by=2",
                "-c:v","libwebp_anim","-quality","64","-compression_level","2","-loop","0",temp.path))
            StickerRenderer.execute(cmd, temp)
            if (!temp.renameTo(preview)) throw IOException("Couldn’t cache the preview.")
        }
        return Clip(source,preview,duration / 1000f,!gif && PostImport.hasAudio(source))
    }

    private fun render(item: Clip, edit: EditSpec): Proof {
        val id = UUID.randomUUID().toString()
        val image = File(root, "$id.webp")
        val audio = if (edit.sound() && item.audio) File(root, "$id.m4a") else null
        try {
            StickerRenderer.render(app, item.source, image, edit)
            audio?.let { StickerRenderer.sound(app, item.source, it, edit) }
            return Proof(item.source, edit, image, audio)
        } catch (e: Exception) {
            image.delete()
            audio?.delete()
            throw e
        }
    }

    fun export(edit: EditSpec, save: Boolean) = work(if (save) "Saving sticker…" else "Rendering preview…") {
        val item = clip ?: return@work
        val previous = proof
        val result = previous?.takeIf { it.source == item.source && it.spec == edit && it.image.exists() &&
            it.audio?.exists() != false } ?: runInterruptible(Dispatchers.IO) { render(item, edit) }
        proof = result
        if (previous != result) withContext(Dispatchers.IO) { previous?.discard() }
        if (save) {
            activate(withContext(Dispatchers.IO) { storage.store(active, result) })
            notice = Notice("Sticker saved", saved = true)
        }
    }

    fun batch(sound: Boolean) = work("Preparing stickers…") {
        var made = 0
        var reason = ""
        clips.forEachIndexed { i, item ->
            busy = "Saving sticker ${i + 1} of ${clips.size}…"
            try {
                val rendered = runInterruptible(Dispatchers.IO) { render(item, EditSpec.original(sound && item.audio)) }
                activate(withContext(Dispatchers.IO) {
                    try { storage.store(active, rendered) } finally { rendered.discard() }
                })
                made++
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { reason = problem(e) }
        }
        notice = Notice("$made of ${clips.size} saved. $reason", made < clips.size, made > 0)
    }

    fun name(pack: Pack?, value: String) = work("Saving pack…") {
        activate(withContext(Dispatchers.IO) { storage.rename(pack, value) })
    }

    fun delete(pack: Pack, file: File?) = work("Removing…") {
        withContext(Dispatchers.IO) { storage.delete(pack, file) }
    }

    private fun Proof.discard() { image.delete(); audio?.delete() }

    private fun problem(e: Exception) = when(e) {
        is java.net.SocketTimeoutException, is java.net.UnknownHostException, is java.net.ConnectException ->
            "Check your connection and try again."
        is SecurityException -> "Access expired. Select the file again."
        is org.json.JSONException -> "This post is private, unavailable or has no playable media."
        is IOException -> e.message?.take(150) ?: "Couldn’t open this clip."
        else -> "Couldn’t process this file. Try another GIF or MP4."
    }
}

private class PackStore(val app: Application) {
    private fun read(dir: File) = Pack(dir, StickerProvider.name(dir), StickerProvider.stickers(dir).toList())
    fun list() = StickerProvider.packs(app).map(::read)

    fun rename(existing: Pack?, name: String): Pack {
        val dir = existing?.dir ?: run {
            if (list().size >= 10) throw IOException("WhatsApp supports 10 packs. Choose another pack.")
            var id = System.currentTimeMillis()
            val root = StickerProvider.root(app)
            while (File(root, id.toString()).exists()) id++
            File(root, id.toString()).also { if (!it.mkdir()) throw IOException("Couldn’t create pack.") }
        }
        try { StickerProvider.setName(dir, name) }
        catch (e: Exception) { if (existing == null) dir.deleteRecursively(); throw e }
        return read(dir)
    }

    fun store(active: String, proof: Proof): Pack {
        val packs = list()
        val current = packs.find { it.dir.name == active } ?: packs.lastOrNull()
        val pack = current?.takeIf { it.stickers.size < 30 } ?: rename(null,
            generateSequence(1) { it + 1 }.map { "Sticker pack $it" }.first { title -> packs.none { it.title == title } })
        if (pack.stickers.any { it.length() == proof.image.length() && it.readBytes().contentEquals(proof.image.readBytes()) &&
                StickerProvider.sound(it).let { audio ->
                    if (proof.audio == null) !audio.exists() else audio.isFile && audio.readBytes().contentEquals(proof.audio.readBytes())
                } }) throw IOException("Already in ${pack.title}. Change the edit or choose another pack.")
        val dir = pack.dir
        val tray = File(dir,"tray.png")
        if (tray.length() == 0L) thumbnail(proof.image, tray)
        var id = System.currentTimeMillis()
        while (File(dir, "$id.webp").exists() || File(dir, "$id.m4a").exists()) id++
        val dest = File(dir, "$id.webp")
        val audio = StickerProvider.sound(dest)
        val tmp = File(dir, "sticker.part")
        try {
            proof.image.copyTo(tmp,true)
            proof.audio?.copyTo(audio)
            // The provider enumerates .webp files. Commit the image only after its sound is complete.
            if (!tmp.renameTo(dest)) throw IOException("Couldn’t save sticker. Check free space.")
        } catch (e: Exception) { audio.delete(); throw e }
        finally { tmp.delete() }
        dir.setLastModified(System.currentTimeMillis())
        return read(dir)
    }

    private fun thumbnail(source: File, dest: File) {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(source)) { d,_,_ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.setTargetSize(96,96)
        }
        val tmp = File(dest.parentFile,"tray.part")
        try {
            if (!tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) } ||
                tmp.length() !in 1..50000L || !tmp.renameTo(dest)) throw IOException("Couldn’t make a pack icon.")
        } finally { bitmap.recycle(); tmp.delete() }
    }

    fun delete(pack: Pack, file: File?) {
        if (file == null) {
            if (!pack.dir.deleteRecursively()) throw IOException("Couldn’t remove the pack.")
        } else {
            if (!file.delete()) throw IOException("Couldn’t remove the sticker.")
            StickerProvider.sound(file).delete()
            val tray = File(pack.dir,"tray.png")
            val next = StickerProvider.stickers(pack.dir).firstOrNull()
            if (next == null) tray.delete() else thumbnail(next,tray)
            pack.dir.setLastModified(System.currentTimeMillis())
        }
    }
}
