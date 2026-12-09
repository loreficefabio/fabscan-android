package it.lorefice.fabscan

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class FabScanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
    }
}
