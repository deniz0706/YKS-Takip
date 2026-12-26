package com.deniz0706.ykstakip.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.IOException
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiImageEncoderTest {
    @Test fun readsDimensionsWithoutTreatingTheNullBoundsBitmapAsFailure() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("question", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            val uri = Uri.fromFile(file)
            val data = AiImageEncoder.encodeJpegDataUrl(context, uri)
            assertTrue(data.startsWith("data:image/jpeg;base64,/9j/"))
            file.writeText("invalid")
            assertThrows(IOException::class.java) { AiImageEncoder.encodeJpegDataUrl(context, uri) }
        } finally {
            bitmap.recycle()
            file.delete()
        }
    }
}
