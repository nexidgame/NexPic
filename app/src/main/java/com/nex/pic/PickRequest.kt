package com.nex.pic

import android.content.ContentResolver
import android.content.Intent

/** Permintaan memilih media dari aplikasi lain (PICK / GET_CONTENT). */
data class PickRequest(val images: Boolean, val videos: Boolean, val multiple: Boolean) {

    fun accepts(m: MediaItem) = if (m.isVideo) videos else images

    fun putInto(i: Intent): Intent = i.putExtra(IMAGES, images).putExtra(VIDEOS, videos).putExtra(MULTI, multiple)

    companion object {
        private const val IMAGES = "pick_images"
        private const val VIDEOS = "pick_videos"
        private const val MULTI = "pick_multi"

        /** Dari intent aplikasi pemanggil; null bila aplikasi dibuka biasa. */
        fun fromCaller(i: Intent, cr: ContentResolver): PickRequest? {
            if (i.action != Intent.ACTION_PICK && i.action != Intent.ACTION_GET_CONTENT) return null
            val types = i.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList()?.takeIf { it.isNotEmpty() }
                ?: listOfNotNull(i.type ?: i.resolveType(cr))
            fun wants(kind: String) = types.isEmpty() ||
                types.any { it == "*/*" || it.startsWith("$kind/") || it.endsWith("/$kind") }
            val img = wants("image")
            val vid = wants("video")
            return PickRequest(img || !vid, vid, i.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
        }

        /** Dari intent internal (MainActivity ke MediaListActivity). */
        fun fromExtras(i: Intent): PickRequest? =
            if (!i.hasExtra(IMAGES)) null
            else PickRequest(i.getBooleanExtra(IMAGES, true), i.getBooleanExtra(VIDEOS, false), i.getBooleanExtra(MULTI, false))
    }
}
