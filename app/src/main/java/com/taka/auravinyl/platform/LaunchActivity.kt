package com.taka.auravinyl.platform

import android.net.Uri
import android.os.Bundle
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity
import com.taka.auravinyl.data.LocalFolderPickerBridge

class LaunchActivity : SpatialLaunchActivity() {
    private var openTreeLauncher: ActivityResultLauncher<Uri?>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openTreeLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                LocalFolderPickerBridge.onFolderPicked?.invoke(uri)
            }
        }
        LocalFolderPickerBridge.onLaunchPicker = {
            runCatching { openTreeLauncher?.launch(null) }
        }
    }

    override fun onDestroy() {
        LocalFolderPickerBridge.onLaunchPicker = null
        super.onDestroy()
    }
}
