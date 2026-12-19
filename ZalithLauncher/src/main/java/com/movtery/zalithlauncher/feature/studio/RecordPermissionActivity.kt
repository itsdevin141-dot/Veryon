package com.movtery.zalithlauncher.feature.studio

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle

/** Transparent screen that asks for the permissions, so the game activity needs no changes. */
class RecordPermissionActivity : Activity() {
    companion object {
        var callback: ((granted: Boolean, code: Int, data: Intent?) -> Unit)? = null
        const val EXTRA_PROJECTION = "projection"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        else askProjection()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) askProjection()
        else done(false, 0, null)
    }

    private fun askProjection() {
        if (!intent.getBooleanExtra(EXTRA_PROJECTION, false)) return done(true, 0, null)
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), 2)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        done(resultCode == RESULT_OK && data != null, resultCode, data)
    }

    private fun done(granted: Boolean, code: Int, data: Intent?) {
        val c = callback
        callback = null
        finish()
        c?.invoke(granted, code, data)
    }

    override fun onDestroy() {
        if (isFinishing) callback = null
        super.onDestroy()
    }
}
