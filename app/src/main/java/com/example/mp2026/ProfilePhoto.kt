package com.example.mp2026

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.AtomicFile
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import java.io.File

internal object ProfilePhoto {
    private fun file(context: Context, uid: String) =
        File(context.filesDir, "avatar-" + Uri.encode(uid) + ".jpg")

    fun show(view: ImageView, uid: String) {
        Glide.with(view).load(file(view.context, uid))
            .skipMemoryCache(true).diskCacheStrategy(DiskCacheStrategy.NONE)
            .circleCrop().placeholder(R.drawable.default_profile_avatar)
            .error(R.drawable.default_profile_avatar).into(view)
    }

    // Called on an IO dispatcher. Keep the previous photo if decoding or writing fails.
    fun save(context: Context, uid: String, uri: Uri) {
        val glide = Glide.with(context.applicationContext)
        val target = glide.asBitmap().load(uri).centerCrop().submit(320, 320)
        try {
            val bitmap = target.get()
            val destination = AtomicFile(file(context, uid))
            val stream = destination.startWrite()
            try {
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream))
                destination.finishWrite(stream)
            } catch (e: Exception) {
                destination.failWrite(stream)
                throw e
            }
        } finally {
            glide.clear(target)
        }
    }
}
