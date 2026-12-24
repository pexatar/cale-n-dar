package it.progetti.calendario.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import it.progetti.calendario.R
import it.progetti.calendario.ui.theme.DotFont
import it.progetti.calendario.ui.theme.Palette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Composes the README artwork (cover, framed screenshots, widget panel) with the app's own typeface and palette, from the raw screenshots in
 * docs/images/raw/ (see ReadmeScreenshotsTest). Output: app/build/readme-art/, to be copied to docs/images/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rGB-w1400dp-h1100dp-land-night-hdpi")
class ReadmeArtTest {

    @get:Rule val compose = createComposeRule()

    private val bezel = Color(0xFF17171A)
    private val edge = Color(0xFF3D3D42)

    private fun picture(path: String) = BitmapFactory.decodeFile("../$path").asImageBitmap()
    private fun raw(name: String) = picture("docs/images/raw/$name.png")

    /** [corner]: radius of the outer corners in dp; the capture is opaque, so what lies outside them is cut away here. */
    private fun save(name: String, corner: Float, content: @Composable () -> Unit) {
        compose.setContent { content() }
        compose.waitForIdle()
        val opaque = compose.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val bitmap = createBitmap(opaque.width, opaque.height)
        val radius = corner * compose.density.density
        Canvas(bitmap).drawRoundRect(
            0f, 0f, opaque.width.toFloat(), opaque.height.toFloat(), radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(opaque, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) },
        )
        File("build/readme-art").mkdirs()
        FileOutputStream("build/readme-art/$name.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A screenshot inside a phone: bezel, camera hole, and a strip where the status bar would be. */
    @Composable
    private fun Phone(screen: String, width: Dp, modifier: Modifier = Modifier, light: Boolean = false) {
        val unit = width / 300
        val outer = RoundedCornerShape(unit * 42)
        val back = if (light) Palette.Light.Background else Palette.Dark.Background
        Column(
            modifier.width(width).clip(outer).background(bezel).border(unit * 1.5f, edge, outer).padding(unit * 9)
                .clip(RoundedCornerShape(unit * 34)).background(back),
        ) {
            Box(Modifier.fillMaxWidth().height(unit * 26), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.size(unit * 13).background(Color(0xFF1C1C20), CircleShape))
            }
            Image(raw(screen), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
        }
    }

    private fun Modifier.dotGrid() = drawBehind {
        val step = 20.dp.toPx()
        var y = step / 2
        while (y < size.height) {
            var x = step / 2
            while (x < size.width) { drawCircle(Color(0xFF1B1B1D), 1.6.dp.toPx(), Offset(x, y)); x += step }
            y += step
        }
    }

    private fun dots(size: Int, spacing: Float = 1f) = TextStyle(fontFamily = DotFont, fontSize = size.sp, letterSpacing = spacing.sp, fontSynthesis = FontSynthesis.None, color = Color.White)

    /** 2:1, the size GitHub also wants for the social preview. */
    @Test fun cover() = save("cover", 28f) {
        Box(Modifier.size(1280.dp, 640.dp).clip(RoundedCornerShape(28.dp)).background(Color.Black).dotGrid()) {
            Phone("week-light", 250.dp, Modifier.align(Alignment.TopStart).offset(985.dp, 150.dp), light = true)
            Phone("agenda", 250.dp, Modifier.align(Alignment.TopStart).offset(655.dp, 150.dp))
            Phone("month", 290.dp, Modifier.align(Alignment.TopStart).offset(800.dp, 56.dp))
            Column(Modifier.align(Alignment.CenterStart).padding(start = 72.dp).width(570.dp)) {
                Box(Modifier.size(132.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(224.dp))
                }
                Spacer(Modifier.height(28.dp))
                Text(buildAnnotatedString { append("CALE("); withStyle(SpanStyle(color = Palette.Red)) { append("N") }; append(")DAR") }, style = dots(82, 0f), maxLines = 1, softWrap = false)
                Spacer(Modifier.height(14.dp))
                Text("A DOT-MATRIX CALENDAR\nFOR ANDROID", style = dots(28).copy(color = Color(0xFFB4B4B8), lineHeight = 40.sp))
            }
        }
    }

    private fun framed(name: String, light: Boolean = false) = save("phone-$name", 360 / 300f * 42) { Phone(name, 360.dp, light = light) }
    @Test fun phoneMonth() = framed("month")
    @Test fun phoneDay() = framed("month-day")
    @Test fun phoneWeek() = framed("week")
    @Test fun phoneAgenda() = framed("agenda")
    @Test fun phoneEditor() = framed("editor")
    @Test fun phoneLight() = framed("week-light", light = true)

    @Test fun widgets() = save("widgets", 28f) {
        Row(
            Modifier.width(1280.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF101012)).dotGrid().padding(vertical = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        ) {
            for (folder in listOf("drawable-night-nodpi", "drawable-nodpi")) for ((widget, width) in listOf("agenda" to 296.dp, "month" to 250.dp)) {
                val shape = RoundedCornerShape(width / (if (widget == "agenda") 231 else 213) * 24)
                Image(picture("app/src/main/res/$folder/widget_preview_$widget.png"), null, Modifier.width(width).clip(shape).border(1.dp, edge, shape), contentScale = ContentScale.FillWidth)
            }
        }
    }
}
