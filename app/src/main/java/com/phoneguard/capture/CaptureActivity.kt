package com.phoneguard.capture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.lifecycleScope
import com.phoneguard.GuardApp
import com.phoneguard.data.EMAIL_OFF
import com.phoneguard.data.EMAIL_PENDING
import com.phoneguard.data.EmailWorker
import com.phoneguard.data.Intrusion
import com.phoneguard.data.TRIGGER_TEST
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * Invisible screen opened over the lock screen. Takes one front-camera photo, reads the location,
 * saves the record, queues the email, and closes itself within a few seconds.
 */
class CaptureActivity : ComponentActivity() {

    private val cameraExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }

        val trigger = intent.getStringExtra(EXTRA_TRIGGER) ?: TRIGGER_TEST
        val attempts = intent.getIntExtra(EXTRA_ATTEMPTS, 0)

        lifecycleScope.launch {
            val time = System.currentTimeMillis()
            // Location and photo at the same time; neither may take long, the screen must close fast.
            val locationJob = CompletableDeferred<Location?>()
            launch { locationJob.complete(withTimeoutOrNull(LOCATION_TIMEOUT_MS) { readLocation() }) }
            val photo = withTimeoutOrNull(PHOTO_TIMEOUT_MS) { takePhoto(time) }
            val location = locationJob.await()

            val app = application as GuardApp
            val emailReady = app.prefs.emailReady()
            val id = app.db.intrusions().insert(
                Intrusion(
                    time = time,
                    trigger = trigger,
                    failedAttempts = attempts,
                    photoPath = photo?.absolutePath,
                    latitude = location?.latitude,
                    longitude = location?.longitude,
                    accuracyMeters = location?.takeIf { it.hasAccuracy() }?.accuracy,
                    emailStatus = if (emailReady) EMAIL_PENDING else EMAIL_OFF,
                ),
            )
            if (emailReady) EmailWorker.enqueue(applicationContext, id)
            finish()
            overridePendingTransitionCompat()
        }
    }

    private suspend fun takePhoto(time: Long): File? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val provider = suspendCancellableCoroutine<ProcessCameraProvider?> { cont ->
            val future = ProcessCameraProvider.getInstance(this)
            future.addListener(
                { cont.resume(runCatching { future.get() }.getOrNull()) },
                ContextCompat.getMainExecutor(this),
            )
        } ?: return null

        fun has(s: CameraSelector) = runCatching { provider.hasCamera(s) }.getOrDefault(false)
        val selector = when {
            has(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
            has(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
            else -> return null
        }
        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
        try {
            provider.unbindAll()
            provider.bindToLifecycle(this, selector, capture)
        } catch (e: Exception) {
            return null
        }
        // Give the camera a moment to adjust to the light.
        delay(700)

        val dir = File(filesDir, "intruders").apply { mkdirs() }
        val file = File(dir, "intruder_$time.jpg")
        val ok = suspendCancellableCoroutine<Boolean> { cont ->
            capture.takePicture(
                ImageCapture.OutputFileOptions.Builder(file).build(),
                cameraExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
            )
        }
        runCatching { provider.unbindAll() }
        return if (ok && file.exists()) file else null
    }

    @SuppressLint("MissingPermission")
    private suspend fun readLocation(): Location? {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return null
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager

        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        val lastKnown = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }

        // Try for a fresh fix; fall back to the last known one.
        val provider = when {
            fine && LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
            LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
            else -> null
        } ?: return lastKnown
        val fresh = withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = androidx.core.os.CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                LocationManagerCompat.getCurrentLocation(lm, provider, signal, ContextCompat.getMainExecutor(this@CaptureActivity)) {
                    if (cont.isActive) cont.resume(it)
                }
            }
        }
        return fresh ?: lastKnown
    }

    private fun overridePendingTransitionCompat() {
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }

    companion object {
        private const val EXTRA_TRIGGER = "trigger"
        private const val EXTRA_ATTEMPTS = "attempts"
        private const val PHOTO_TIMEOUT_MS = 6_000L
        private const val LOCATION_TIMEOUT_MS = 6_000L
        private const val FRESH_FIX_TIMEOUT_MS = 4_500L

        fun intent(context: Context, trigger: String, attempts: Int): Intent =
            Intent(context, CaptureActivity::class.java)
                .putExtra(EXTRA_TRIGGER, trigger)
                .putExtra(EXTRA_ATTEMPTS, attempts)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
                )
    }
}
