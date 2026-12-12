package heizige.kk.khatkit.app.feature.settings

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import androidx.core.content.ContextCompat
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.settings.helper.DonationPaymentLinkHelper
import heizige.kk.khatkit.app.feature.settings.helper.DonationQrHelper
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DonationQrResourceTest {
    @Test
    fun `bundled and exported WeChat QR preserve the payment destination`() {
        assertQr(
            R.drawable.donate_wechat_qr,
            "wxp://f2f0BYJU7FHYqAPrDQLmsw41Jt4NGKO94p_yrAHiQeUJPJ8",
        )
    }

    @Test
    fun `bundled and exported Alipay QR preserve the payment destination`() {
        assertQr(
            R.drawable.donate_alipay_qr,
            "https://qr.alipay.com/fkx12240cdgdefoj6flf078",
        )
    }

    private fun assertQr(resource: Int, expected: String) {
        val context = RuntimeEnvironment.getApplication()
        assertTrue(ContextCompat.getDrawable(context, resource) is BitmapDrawable)
        assertEquals(expected, DonationPaymentLinkHelper.read(context, resource))

        val output = ByteArrayOutputStream()
        DonationQrHelper.writePng(context, resource, output)
        val png = output.toByteArray()
        val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size)
        try {
            assertEquals(1024, bitmap.width)
            assertEquals(1024, bitmap.height)
            assertEquals(Color.WHITE, bitmap.getPixel(0, 0))
            assertEquals(Color.WHITE, bitmap.getPixel(bitmap.width / 2, 8))
            assertEquals(expected, decode(bitmap))
        } finally {
            bitmap.recycle()
        }
    }

    private fun decode(bitmap: Bitmap): String? {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return DonationPaymentLinkHelper.decode(bitmap.width, bitmap.height, pixels)
    }
}
