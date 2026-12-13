package com.xt5recipe.app

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.xt5recipe.app.domain.model.DiscoveredCamera
import com.xt5recipe.app.ui.MainViewModel
import com.xt5recipe.app.ui.XT5StudioApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as XT5Application
        MainViewModel.Factory(
            repository = app.recipeRepository,
            connectionManager = app.connectionManager
        )
    }

    private var pendingUsbCamera: DiscoveredCamera? = null

    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_USB_PERMISSION) return
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
            val targetCamera = pendingUsbCamera
            pendingUsbCamera = null
            if (granted) {
                viewModel.showInfoToast("USB-C OTG izni onaylandı, X-T5'e bağlanılıyor...")
                if (targetCamera != null) {
                    viewModel.connectCamera(targetCamera)
                } else {
                    viewModel.scanCameras()
                }
            } else {
                viewModel.showInfoToast("USB-C OTG erişim izni reddedildi.")
            }
        }
    }

    private val blePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it } && hasRequiredBlePermissions()
        viewModel.updateBlePermissionState(allGranted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ContextCompat.registerReceiver(
            this,
            usbPermissionReceiver,
            IntentFilter(ACTION_USB_PERMISSION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.usbPermissionRequests.collect { camera ->
                    requestUsbPermissionFor(camera)
                }
            }
        }

        viewModel.updateBlePermissionState(hasRequiredBlePermissions())
        handleUsbIntent(intent)

        setContent {
            XT5StudioApp(
                viewModel = viewModel,
                onRequestBlePermissions = ::requestBlePermissions
            )
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(usbPermissionReceiver) }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        viewModel.updateBlePermissionState(hasRequiredBlePermissions())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleUsbIntent(intent)
    }

    private fun handleUsbIntent(intent: Intent?) {
        if (intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            viewModel.onUsbCameraAttached()
        }
    }

    private fun requestUsbPermissionFor(camera: DiscoveredCamera) {
        val usbTransport = viewModel.connectionManager.usbTransport
        val device = usbTransport.findConnectedFujifilmUsbDevice()
        if (device == null) {
            viewModel.showInfoToast("USB-C OTG üzerinde Fujifilm X-T5 bulunamadı. OTG ve kabloyu kontrol edin.")
            return
        }
        pendingUsbCamera = camera
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val permIntent = Intent(ACTION_USB_PERMISSION).setPackage(packageName)
        val pendingIntent = PendingIntent.getBroadcast(this, USB_PERM_REQ_CODE, permIntent, flags)
        usbTransport.requestUsbPermission(device, pendingIntent)
    }

    private fun requiredBlePermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun hasRequiredBlePermissions(): Boolean {
        return requiredBlePermissions().all { permission ->
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestBlePermissions() {
        blePermissionLauncher.launch(requiredBlePermissions())
    }

    companion object {
        private const val ACTION_USB_PERMISSION = "com.xt5recipe.app.USB_PERMISSION"
        private const val USB_PERM_REQ_CODE = 5501
    }
}
