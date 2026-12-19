package com.handvision.app

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import androidx.camera.core.CameraControl

object Torch {
    @Volatile var on = false
    @Volatile var camControl: CameraControl? = null
    private var backId: String? = null
    private var inited = false

    fun init(ctx: Context) {
        if (inited) return
        inited = true
        try {
            val cm = ctx.applicationContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            backId = cm.cameraIdList.firstOrNull {
                val ch = cm.getCameraCharacteristics(it)
                ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == backId && camControl == null) on = enabled
                }
            }, Handler(Looper.getMainLooper()))
        } catch (e: Throwable) {}
    }

    fun toggle(ctx: Context): Boolean = set(ctx, !on)

    fun set(ctx: Context, v: Boolean): Boolean {
        try {
            val cc = camControl
            if (cc != null) { cc.enableTorch(v); on = v; return true }
            val id = backId ?: return false
            val cm = ctx.applicationContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cm.setTorchMode(id, v)
            on = v
            return true
        } catch (e: Throwable) {
            return false
        }
    }

    fun release() { if (camControl != null) on = false; camControl = null }
}
