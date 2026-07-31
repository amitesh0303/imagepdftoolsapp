package com.amitesh.imagepdftools

import android.app.Application
import com.amitesh.imagepdftools.core.FileUtils
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class ImagePdfToolsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // PDFBox needs this before any font or resource lookup happens.
        PDFBoxResourceLoader.init(applicationContext)
        // Stale intermediates from a previous run are never useful.
        runCatching { FileUtils.clearWork(this) }
    }
}
