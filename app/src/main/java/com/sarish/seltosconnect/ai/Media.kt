package com.sarish.seltosconnect.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File

object Media {

    /** A content:// URI the camera app can write a photo to. */
    fun newPhotoUri(c: Context): Uri {
        val dir = File(c.cacheDir, "photos").apply { mkdirs() }
        val f = File(dir, "photo_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(c, "${c.packageName}.files", f)
    }

    /** Load, fix rotation, shrink to maxDim and return base64 JPEG (keeps requests small and cheap). */
    fun imageBase64(c: Context, uri: Uri, maxDim: Int = 1600): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) sample *= 2
        val bmp = c.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw AiException("Couldn't open that photo.")

        val rotation = try {
            c.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) { 0f }

        val scale = minOf(1f, maxDim.toFloat() / maxOf(bmp.width, bmp.height))
        val m = Matrix().apply { postScale(scale, scale); postRotate(rotation) }
        val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        val bytes = ByteArrayOutputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 85, it); it.toByteArray() }
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun readBytes(c: Context, uri: Uri): ByteArray =
        c.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw AiException("Couldn't read that file.")
}

/** Records a short AAC clip for noise diagnosis. Needs RECORD_AUDIO. */
class NoiseRecorder(private val c: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null

    fun start() {
        val f = File(c.cacheDir, "noise.aac").also { file = it; it.delete() }
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(c) else MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioSamplingRate(44100)
        r.setAudioEncodingBitRate(128_000)
        r.setMaxDuration(15_000)
        r.setOutputFile(f.absolutePath)
        r.prepare(); r.start()
        rec = r
    }

    /** Stops and returns base64 audio with MIME type "audio/aac". */
    fun stop(): String {
        try { rec?.stop() } catch (_: Exception) { }
        rec?.release(); rec = null
        val bytes = file?.readBytes() ?: throw AiException("Nothing was recorded.")
        if (bytes.size < 2000) throw AiException("Recording too short. Hold the phone near the noise for 5–10 seconds.")
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun cancel() { try { rec?.stop() } catch (_: Exception) { }; rec?.release(); rec = null }
}
