package com.clawstack.hermitcloud

import android.Manifest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActivityResultCrashRegressionTest {

    @Test
    fun mainActivitySupportsUpper16BitActivityResultLaunchersWithoutThrowing() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)

        val permLauncher = activity.activityResultRegistry.register(
            "test_perms",
            ActivityResultContracts.RequestMultiplePermissions()
        ) {}
        permLauncher.launch(arrayOf(Manifest.permission.READ_MEDIA_IMAGES))

        val pickerLauncher = activity.activityResultRegistry.register(
            "test_picker",
            ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
        ) {}
        pickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        )

        val docLauncher = activity.activityResultRegistry.register(
            "test_doc",
            ActivityResultContracts.GetContent()
        ) {}
        docLauncher.launch("*/*")
    }
}
