package com.taka.auravinyl.platform

import com.taka.auravinyl.content.SpectrumPermission
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity
import com.taka.auravinyl.data.LocalFolderPickerBridge

class LaunchActivity : SpatialLaunchActivity() {
    private var audioCallback: Any? = null
    private var openTreeLauncher: ActivityResultLauncher<Uri?>? = null
    private var waitingHand: ((Boolean) -> Unit)? = null
    private var waitingAudio: ((Boolean) -> Unit)? = null
    private var waitingShare: ((Int, android.content.Intent?) -> Unit)? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ask=registerForActivityResult(ActivityResultContracts.RequestPermission()){ granted ->
            val reply = waitingAudio
            waitingAudio = null
            reply?.invoke(granted)
        }
        // Preserve the folder picker's registry key across upgrades.
        SpectrumPermission.request = { reply ->
            if (waitingAudio != null) reply(false)
            else {
                waitingAudio = reply
                try { ask.launch(android.Manifest.permission.RECORD_AUDIO) }
                catch (_: RuntimeException) { waitingAudio = null; reply(false) }
            }
        }
        audioCallback = SpectrumPermission.request
        openTreeLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                LocalFolderPickerBridge.onFolderPicked?.invoke(uri)
            }
        }
        val projection = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val reply = waitingShare
            waitingShare = null
            reply?.invoke(it.resultCode, it.data)
        }
        SpectrumPermission.share = { reply ->
            if (waitingShare != null) reply(RESULT_CANCELED, null)
            else {
                waitingShare = reply
                try {
                    val manager = getSystemService(android.media.projection.MediaProjectionManager::class.java)
                    projection.launch(requireNotNull(manager).createScreenCaptureIntent())
                } catch (_: RuntimeException) { waitingShare = null; reply(RESULT_CANCELED, null) }
            }
        }
        val hand = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val reply=waitingHand;waitingHand=null;reply?.invoke(granted)
        }
        SpectrumPermission.hands={ reply ->
            if(waitingHand!=null)reply(false)
            else{
                waitingHand=reply
                try{hand.launch(com.taka.auravinyl.content.PalmFeed.PERMISSION)}
                catch(_:RuntimeException){waitingHand=null;reply(false)}
            }
        }
        LocalFolderPickerBridge.onLaunchPicker = {
            runCatching { openTreeLauncher?.launch(null) }
        }
    }

    override fun onDestroy() {
        if (audioCallback != null && SpectrumPermission.request === audioCallback) {
            SpectrumPermission.request = null
            SpectrumPermission.hands = null
            SpectrumPermission.share = null
            LocalFolderPickerBridge.onLaunchPicker = null
        }
        // The spatial player can outlive the launch Activity. Retire all
        // requests before replying so an old result cannot finish one twice.
        val oldAudio = waitingAudio
        val oldShare = waitingShare
        val oldHand = waitingHand
        waitingAudio = null
        waitingShare = null
        waitingHand = null
        oldAudio?.invoke(false)
        oldShare?.invoke(RESULT_CANCELED, null)
        oldHand?.invoke(false)
        audioCallback = null
        openTreeLauncher = null
        super.onDestroy()
    }
}
