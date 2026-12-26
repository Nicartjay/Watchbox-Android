package space.nicart.watchbox.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws a crisp, full-bleed vector national flag artwork for the Top 20 trending countries.
 *
 * Rendered natively on Compose [Canvas] so flag design posters stay razor-sharp at any display
 * density without external network calls or blurry scaled emoji bitmaps.
 */
@Composable
internal fun CountryFlagCanvas(
    countryCode: String,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        when (countryCode.uppercase()) {
            "PH" -> drawPhilippines()
            "US" -> drawUnitedStates()
            "JP" -> drawJapan()
            "KR" -> drawSouthKorea()
            "GB" -> drawUnitedKingdom()
            "CA" -> drawCanada()
            "AU" -> drawAustralia()
            "IN" -> drawIndia()
            "ID" -> drawIndonesia()
            "TH" -> drawThailand()
            "SG" -> drawSingapore()
            "TW" -> drawTaiwan()
            "FR" -> drawVerticalTricolor(Color(0xFF0055A4), Color.White, Color(0xFFEF4135))
            "IT" -> drawVerticalTricolor(Color(0xFF009246), Color.White, Color(0xFFCE2B37))
            "DE" -> drawHorizontalTricolor(Color(0xFF141414), Color(0xFFDD0000), Color(0xFFFFCE00))
            "ES" -> drawSpain()
            "BR" -> drawBrazil()
            "MX" -> drawMexico()
            "TR" -> drawTurkey()
            "SE" -> drawSweden()
            "HK" -> drawHongKong()
            "MY" -> drawMalaysia()
            "NL" -> drawHorizontalTricolor(Color(0xFFAE1C28), Color.White, Color(0xFF21468B))
            "PL" -> drawHorizontalBicolor(Color.White, Color(0xFFDC143C))
            "AR" -> drawArgentina()
            "NO" -> drawNordicCross(Color(0xFFBA0C2F), Color.White, Color(0xFF00205B))
            "DK" -> drawNordicCross(Color(0xFFC8102E), Color.White, null)
            "FI" -> drawNordicCross(Color.White, Color(0xFF003580), null)
            "NZ" -> drawNewZealand()
            "VN" -> drawVietnam()
            "BE" -> drawVerticalTricolor(Color(0xFF141414), Color(0xFFFDDA24), Color(0xFFEF3340))
            "PT" -> drawPortugal()
            "AE" -> drawUae()
            "ZA" -> drawSouthAfrica()
            else -> drawFallbackFlag(countryCode)
        }
    }
}

private fun DrawScope.drawPhilippines() {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFF0038A8), Offset.Zero, Size(w, h * 0.5f))
    drawRect(Color(0xFFCE1126), Offset(0f, h * 0.5f), Size(w, h * 0.5f))
    val triangle = Path().apply {
        moveTo(0f, 0f)
        lineTo(w * 0.44f, h * 0.5f)
        lineTo(0f, h)
        close()
    }
    drawPath(triangle, Color.White)

    val gold = Color(0xFFFCD116)
    val sunCenter = Offset(w * 0.16f, h * 0.5f)
    val sunRadius = min(w, h) * 0.085f
    drawCircle(gold, radius = sunRadius, center = sunCenter)
    for (i in 0 until 8) {
        val angle = i * (PI / 4.0)
        val rayLen = sunRadius * 2.05f
        drawLine(
            color = gold,
            start = sunCenter,
            end = Offset(
                sunCenter.x + (cos(angle) * rayLen).toFloat(),
                sunCenter.y + (sin(angle) * rayLen).toFloat(),
            ),
            strokeWidth = sunRadius * 0.42f,
            cap = StrokeCap.Round,
        )
    }
    val starR = min(w, h) * 0.045f
    drawFivePointStar(Offset(w * 0.065f, h * 0.16f), starR, gold)
    drawFivePointStar(Offset(w * 0.065f, h * 0.84f), starR, gold)
    drawFivePointStar(Offset(w * 0.35f, h * 0.5f), starR, gold)
}

private fun DrawScope.drawUnitedStates() {
    val w = size.width
    val h = size.height
    val stripeH = h / 13f
    for (i in 0 until 13) {
        drawRect(
            color = if (i % 2 == 0) Color(0xFFB22234) else Color.White,
            topLeft = Offset(0f, i * stripeH),
            size = Size(w, stripeH + 0.5f),
        )
    }
    val cantonW = w * 0.42f
    val cantonH = stripeH * 7f
    drawRect(Color(0xFF3C3B6E), Offset.Zero, Size(cantonW, cantonH))

    val starR = min(cantonW, cantonH) * 0.055f
    val rows = 5
    val cols = 6
    for (r in 0 until rows) {
        val cy = cantonH * (r + 0.8f) / (rows + 0.6f)
        for (c in 0 until cols) {
            val cx = cantonW * (c + 0.7f) / (cols + 0.4f)
            drawFivePointStar(Offset(cx, cy), starR, Color.White)
        }
    }
}

private fun DrawScope.drawJapan() {
    drawRect(Color.White)
    drawCircle(
        color = Color(0xFFBC002D),
        radius = min(size.width, size.height) * 0.29f,
        center = center,
    )
}

private fun DrawScope.drawSouthKorea() {
    val w = size.width
    val h = size.height
    drawRect(Color.White)
    val r = min(w, h) * 0.24f
    // Upper red half, lower blue half + yin-yang lobes
    drawArc(
        color = Color(0xFFCD2E3A),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - r, center.y - r),
        size = Size(r * 2f, r * 2f),
    )
    drawArc(
        color = Color(0xFF0047A0),
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - r, center.y - r),
        size = Size(r * 2f, r * 2f),
    )
    drawCircle(Color(0xFFCD2E3A), radius = r * 0.5f, center = Offset(center.x - r * 0.5f, center.y))
    drawCircle(Color(0xFF0047A0), radius = r * 0.5f, center = Offset(center.x + r * 0.5f, center.y))

    // Four stylized corner trigrams
    val barW = r * 0.95f
    val barH = r * 0.14f
    val gap = barH * 1.65f
    val corners = listOf(
        Triple(Offset(w * 0.22f, h * 0.24f), -35f, booleanArrayOf(false, false, false)),
        Triple(Offset(w * 0.78f, h * 0.24f), 35f, booleanArrayOf(true, false, true)),
        Triple(Offset(w * 0.22f, h * 0.76f), 35f, booleanArrayOf(false, true, false)),
        Triple(Offset(w * 0.78f, h * 0.76f), -35f, booleanArrayOf(true, true, true)),
    )
    corners.forEach { (pivot, angle, broken) ->
        rotate(degrees = angle, pivot = pivot) {
            for (i in -1..1) {
                val y = pivot.y + i * gap - barH * 0.5f
                if (broken[i + 1]) {
                    val half = barW * 0.44f
                    drawRect(Color(0xFF141414), Offset(pivot.x - barW * 0.5f, y), Size(half, barH))
                    drawRect(Color(0xFF141414), Offset(pivot.x + barW * 0.5f - half, y), Size(half, barH))
                } else {
                    drawRect(Color(0xFF141414), Offset(pivot.x - barW * 0.5f, y), Size(barW, barH))
                }
            }
        }
    }
}

private fun DrawScope.drawUnitedKingdom(bounds: Size = size, topLeft: Offset = Offset.Zero) {
    val w = bounds.width
    val h = bounds.height
    val x0 = topLeft.x
    val y0 = topLeft.y
    drawRect(Color(0xFF012169), topLeft, bounds)

    val whiteDiag = min(w, h) * 0.18f
    val redDiag = min(w, h) * 0.09f
    drawLine(Color.White, Offset(x0, y0), Offset(x0 + w, y0 + h), strokeWidth = whiteDiag)
    drawLine(Color.White, Offset(x0 + w, y0), Offset(x0, y0 + h), strokeWidth = whiteDiag)
    drawLine(Color(0xFFC8102E), Offset(x0, y0), Offset(x0 + w, y0 + h), strokeWidth = redDiag)
    drawLine(Color(0xFFC8102E), Offset(x0 + w, y0), Offset(x0, y0 + h), strokeWidth = redDiag)

    val whiteCross = min(w, h) * 0.28f
    val redCross = min(w, h) * 0.16f
    drawRect(Color.White, Offset(x0 + (w - whiteCross) * 0.5f, y0), Size(whiteCross, h))
    drawRect(Color.White, Offset(x0, y0 + (h - whiteCross) * 0.5f), Size(w, whiteCross))
    drawRect(Color(0xFFC8102E), Offset(x0 + (w - redCross) * 0.5f, y0), Size(redCross, h))
    drawRect(Color(0xFFC8102E), Offset(x0, y0 + (h - redCross) * 0.5f), Size(w, redCross))
}

private fun DrawScope.drawCanada() {
    val w = size.width
    val h = size.height
    val red = Color(0xFFFF0000)
    drawRect(Color.White)
    drawRect(red, Offset.Zero, Size(w * 0.25f, h))
    drawRect(red, Offset(w * 0.75f, 0f), Size(w * 0.25f, h))

    // Stylized geometric maple leaf silhouette in center
    val cx = w * 0.5f
    val cy = h * 0.52f
    val s = min(w, h) * 0.28f
    val leaf = Path().apply {
        moveTo(cx, cy - s)
        lineTo(cx + s * 0.22f, cy - s * 0.35f)
        lineTo(cx + s * 0.75f, cy - s * 0.45f)
        lineTo(cx + s * 0.55f, cy - s * 0.05f)
        lineTo(cx + s * 0.85f, cy + s * 0.15f)
        lineTo(cx + s * 0.35f, cy + s * 0.42f)
        lineTo(cx + s * 0.42f, cy + s * 0.62f)
        lineTo(cx + s * 0.06f, cy + s * 0.54f)
        lineTo(cx + s * 0.06f, cy + s * 0.92f)
        lineTo(cx - s * 0.06f, cy + s * 0.92f)
        lineTo(cx - s * 0.06f, cy + s * 0.54f)
        lineTo(cx - s * 0.42f, cy + s * 0.62f)
        lineTo(cx - s * 0.35f, cy + s * 0.42f)
        lineTo(cx - s * 0.85f, cy + s * 0.15f)
        lineTo(cx - s * 0.55f, cy - s * 0.05f)
        lineTo(cx - s * 0.75f, cy - s * 0.45f)
        lineTo(cx - s * 0.22f, cy - s * 0.35f)
        close()
    }
    drawPath(leaf, red)
}

private fun DrawScope.drawAustralia() {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFF00008B))
    drawUnitedKingdom(bounds = Size(w * 0.48f, h * 0.48f), topLeft = Offset.Zero)
    drawFivePointStar(Offset(w * 0.24f, h * 0.74f), min(w, h) * 0.10f, Color.White)
    val s = min(w, h) * 0.055f
    drawFivePointStar(Offset(w * 0.74f, h * 0.20f), s, Color.White)
    drawFivePointStar(Offset(w * 0.63f, h * 0.44f), s, Color.White)
    drawFivePointStar(Offset(w * 0.84f, h * 0.39f), s, Color.White)
    drawFivePointStar(Offset(w * 0.75f, h * 0.78f), s, Color.White)
    drawFivePointStar(Offset(w * 0.80f, h * 0.55f), s * 0.65f, Color.White)
}

private fun DrawScope.drawIndia() {
    drawHorizontalTricolor(Color(0xFFFF9933), Color.White, Color(0xFF138808))
    val navy = Color(0xFF000080)
    val r = min(size.width, size.height) * 0.13f
    drawCircle(navy, radius = r, center = center, style = Stroke(width = r * 0.16f))
    for (i in 0 until 12) {
        val angle = i * (PI / 6.0)
        drawLine(
            color = navy,
            start = center,
            end = Offset(center.x + (cos(angle) * r).toFloat(), center.y + (sin(angle) * r).toFloat()),
            strokeWidth = r * 0.08f,
        )
    }
}

private fun DrawScope.drawIndonesia() {
    drawRect(Color(0xFFCE1126), Offset.Zero, Size(size.width, size.height * 0.5f))
    drawRect(Color.White, Offset(0f, size.height * 0.5f), Size(size.width, size.height * 0.5f))
}

private fun DrawScope.drawThailand() {
    val w = size.width
    val h = size.height
    val unit = h / 6f
    drawRect(Color(0xFFA51931), Offset(0f, 0f), Size(w, unit))
    drawRect(Color.White, Offset(0f, unit), Size(w, unit))
    drawRect(Color(0xFF2D2A4A), Offset(0f, unit * 2f), Size(w, unit * 2f))
    drawRect(Color.White, Offset(0f, unit * 4f), Size(w, unit))
    drawRect(Color(0xFFA51931), Offset(0f, unit * 5f), Size(w, unit))
}

private fun DrawScope.drawSingapore() {
    val w = size.width
    val h = size.height
    val red = Color(0xFFEF3340)
    drawRect(red, Offset.Zero, Size(w, h * 0.5f))
    drawRect(Color.White, Offset(0f, h * 0.5f), Size(w, h * 0.5f))

    val crescentR = h * 0.16f
    val cCenter = Offset(w * 0.20f, h * 0.25f)
    drawCircle(Color.White, radius = crescentR, center = cCenter)
    drawCircle(red, radius = crescentR * 0.88f, center = Offset(cCenter.x + crescentR * 0.40f, cCenter.y))

    val ringCenter = Offset(w * 0.30f, h * 0.25f)
    val ringR = h * 0.09f
    val starR = h * 0.032f
    for (i in 0 until 5) {
        val angle = -PI / 2.0 + i * (2.0 * PI / 5.0)
        drawFivePointStar(
            Offset(
                ringCenter.x + (cos(angle) * ringR).toFloat(),
                ringCenter.y + (sin(angle) * ringR).toFloat(),
            ),
            starR,
            Color.White,
        )
    }
}

private fun DrawScope.drawTaiwan() {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFFFE0000))
    drawRect(Color(0xFF000095), Offset.Zero, Size(w * 0.5f, h * 0.5f))
    val sunCenter = Offset(w * 0.25f, h * 0.25f)
    val sunR = min(w, h) * 0.09f
    for (i in 0 until 12) {
        val angle = i * (PI / 6.0)
        drawLine(
            color = Color.White,
            start = sunCenter,
            end = Offset(
                sunCenter.x + (cos(angle) * sunR * 1.9f).toFloat(),
                sunCenter.y + (sin(angle) * sunR * 1.9f).toFloat(),
            ),
            strokeWidth = sunR * 0.32f,
            cap = StrokeCap.Round,
        )
    }
    drawCircle(Color(0xFF000095), radius = sunR * 1.08f, center = sunCenter)
    drawCircle(Color.White, radius = sunR * 0.85f, center = sunCenter)
}

private fun DrawScope.drawSpain() {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFFAA151B), Offset(0f, 0f), Size(w, h * 0.25f))
    drawRect(Color(0xFFF1BF00), Offset(0f, h * 0.25f), Size(w, h * 0.5f))
    drawRect(Color(0xFFAA151B), Offset(0f, h * 0.75f), Size(w, h * 0.25f))
    // Minimal coat-of-arms crest mark
    val crestW = min(w, h) * 0.18f
    val crestH = crestW * 1.25f
    drawRect(
        color = Color(0xFFAA151B),
        topLeft = Offset(w * 0.24f, center.y - crestH * 0.5f),
        size = Size(crestW, crestH),
    )
    drawRect(
        color = Color(0xFFF1BF00),
        topLeft = Offset(w * 0.24f + crestW * 0.25f, center.y - crestH * 0.25f),
        size = Size(crestW * 0.5f, crestH * 0.5f),
    )
}

private fun DrawScope.drawBrazil() {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFF009C3B))
    val diamond = Path().apply {
        moveTo(w * 0.5f, h * 0.12f)
        lineTo(w * 0.88f, h * 0.5f)
        lineTo(w * 0.5f, h * 0.88f)
        lineTo(w * 0.12f, h * 0.5f)
        close()
    }
    drawPath(diamond, Color(0xFFFFDF00))
    val globeR = min(w, h) * 0.24f
    drawCircle(Color(0xFF002776), radius = globeR, center = center)
    drawLine(
        color = Color.White,
        start = Offset(center.x - globeR * 0.92f, center.y - globeR * 0.18f),
        end = Offset(center.x + globeR * 0.92f, center.y + globeR * 0.26f),
        strokeWidth = globeR * 0.20f,
    )
}

private fun DrawScope.drawMexico() {
    drawVerticalTricolor(Color(0xFF006847), Color.White, Color(0xFFCE1126))
    val r = min(size.width, size.height) * 0.13f
    drawCircle(Color(0xFF8C5A2B), radius = r, center = center)
    drawCircle(Color(0xFFD4AF37), radius = r * 0.55f, center = center)
}

private fun DrawScope.drawTurkey() {
    val w = size.width
    val h = size.height
    val red = Color(0xFFE30A17)
    drawRect(red)
    val cR = min(w, h) * 0.24f
    val cCenter = Offset(w * 0.40f, h * 0.5f)
    drawCircle(Color.White, radius = cR, center = cCenter)
    drawCircle(red, radius = cR * 0.80f, center = Offset(cCenter.x + cR * 0.28f, cCenter.y))
    drawFivePointStar(Offset(w * 0.62f, h * 0.5f), cR * 0.45f, Color.White)
}

private fun DrawScope.drawSweden() {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFF006AA7))
    val bar = min(w, h) * 0.20f
    drawRect(Color(0xFFFECC00), Offset(w * 0.30f, 0f), Size(bar, h))
    drawRect(Color(0xFFFECC00), Offset(0f, (h - bar) * 0.5f), Size(w, bar))
}

private fun DrawScope.drawVerticalTricolor(left: Color, middle: Color, right: Color) {
    val third = size.width / 3f
    drawRect(left, Offset(0f, 0f), Size(third + 0.5f, size.height))
    drawRect(middle, Offset(third, 0f), Size(third + 0.5f, size.height))
    drawRect(right, Offset(third * 2f, 0f), Size(third + 0.5f, size.height))
}

private fun DrawScope.drawHorizontalTricolor(top: Color, middle: Color, bottom: Color) {
    val third = size.height / 3f
    drawRect(top, Offset(0f, 0f), Size(size.width, third + 0.5f))
    drawRect(middle, Offset(0f, third), Size(size.width, third + 0.5f))
    drawRect(bottom, Offset(0f, third * 2f), Size(size.width, third + 0.5f))
}

private fun DrawScope.drawHorizontalBicolor(top: Color, bottom: Color) {
    drawRect(top, Offset.Zero, Size(size.width, size.height * 0.5f))
    drawRect(bottom, Offset(0f, size.height * 0.5f), Size(size.width, size.height * 0.5f))
}

private fun DrawScope.drawHongKong() {
    drawRect(Color(0xFFDE2910))
    val petalR = min(size.width, size.height) * 0.12f
    val ringR = petalR * 1.15f
    for (i in 0 until 5) {
        val angle = -PI / 2.0 + i * (2.0 * PI / 5.0)
        drawCircle(
            color = Color.White,
            radius = petalR,
            center = Offset(
                center.x + (cos(angle) * ringR).toFloat(),
                center.y + (sin(angle) * ringR).toFloat(),
            ),
        )
    }
    drawCircle(Color(0xFFDE2910), radius = petalR * 0.45f, center = center)
}

private fun DrawScope.drawMalaysia() {
    val w = size.width
    val h = size.height
    val stripeH = h / 14f
    for (i in 0 until 14) {
        drawRect(
            color = if (i % 2 == 0) Color(0xFFCC0001) else Color.White,
            topLeft = Offset(0f, i * stripeH),
            size = Size(w, stripeH + 0.5f),
        )
    }
    val cantonW = w * 0.5f
    val cantonH = stripeH * 8f
    drawRect(Color(0xFF010066), Offset.Zero, Size(cantonW, cantonH))
    val gold = Color(0xFFFFCC00)
    val cR = cantonH * 0.30f
    val cCenter = Offset(cantonW * 0.38f, cantonH * 0.5f)
    drawCircle(gold, radius = cR, center = cCenter)
    drawCircle(Color(0xFF010066), radius = cR * 0.84f, center = Offset(cCenter.x + cR * 0.34f, cCenter.y))
    drawFivePointStar(Offset(cantonW * 0.66f, cantonH * 0.5f), cR * 0.72f, gold)
}

private fun DrawScope.drawArgentina() {
    drawHorizontalTricolor(Color(0xFF74ACDF), Color.White, Color(0xFF74ACDF))
    drawCircle(Color(0xFFF6B40E), radius = min(size.width, size.height) * 0.13f, center = center)
}

private fun DrawScope.drawNordicCross(bg: Color, outerCross: Color, innerCross: Color?) {
    val w = size.width
    val h = size.height
    drawRect(bg)
    val outer = min(w, h) * 0.22f
    drawRect(outerCross, Offset(w * 0.28f, 0f), Size(outer, h))
    drawRect(outerCross, Offset(0f, (h - outer) * 0.5f), Size(w, outer))
    if (innerCross != null) {
        val inner = outer * 0.55f
        val offset = (outer - inner) * 0.5f
        drawRect(innerCross, Offset(w * 0.28f + offset, 0f), Size(inner, h))
        drawRect(innerCross, Offset(0f, (h - inner) * 0.5f), Size(w, inner))
    }
}

private fun DrawScope.drawNewZealand() {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFF00247D))
    drawUnitedKingdom(bounds = Size(w * 0.48f, h * 0.48f), topLeft = Offset.Zero)
    val s = min(w, h) * 0.065f
    listOf(
        Offset(w * 0.75f, h * 0.20f),
        Offset(w * 0.64f, h * 0.44f),
        Offset(w * 0.85f, h * 0.40f),
        Offset(w * 0.75f, h * 0.78f),
    ).forEach { pt ->
        drawFivePointStar(pt, s * 1.25f, Color.White)
        drawFivePointStar(pt, s * 0.85f, Color(0xFFCC142B))
    }
}

private fun DrawScope.drawVietnam() {
    drawRect(Color(0xFFDA251D))
    drawFivePointStar(center, min(size.width, size.height) * 0.28f, Color(0xFFFFFF00))
}

private fun DrawScope.drawPortugal() {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFF006600), Offset.Zero, Size(w * 0.40f, h))
    drawRect(Color(0xFFFF0000), Offset(w * 0.40f, 0f), Size(w * 0.60f, h))
    drawCircle(Color(0xFFFFCC00), radius = min(w, h) * 0.20f, center = Offset(w * 0.40f, h * 0.5f))
    drawCircle(Color(0xFFFF0000), radius = min(w, h) * 0.12f, center = Offset(w * 0.40f, h * 0.5f))
}

private fun DrawScope.drawUae() {
    val w = size.width
    val h = size.height
    drawHorizontalTricolor(Color(0xFF00732F), Color.White, Color(0xFF141414))
    drawRect(Color(0xFFFF0000), Offset.Zero, Size(w * 0.26f, h))
}

private fun DrawScope.drawSouthAfrica() {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFFE03C31), Offset.Zero, Size(w, h * 0.5f))
    drawRect(Color(0xFF001489), Offset(0f, h * 0.5f), Size(w, h * 0.5f))
    drawRect(Color.White, Offset(0f, h * 0.36f), Size(w, h * 0.28f))
    drawRect(Color(0xFF007749), Offset(0f, h * 0.40f), Size(w, h * 0.20f))
    val outerTri = Path().apply {
        moveTo(0f, 0f)
        lineTo(w * 0.44f, h * 0.5f)
        lineTo(0f, h)
        close()
    }
    drawPath(outerTri, Color(0xFF007749))
    val goldTri = Path().apply {
        moveTo(0f, h * 0.14f)
        lineTo(w * 0.30f, h * 0.5f)
        lineTo(0f, h * 0.86f)
        close()
    }
    drawPath(goldTri, Color(0xFFFFB81C))
    val blackTri = Path().apply {
        moveTo(0f, h * 0.22f)
        lineTo(w * 0.23f, h * 0.5f)
        lineTo(0f, h * 0.78f)
        close()
    }
    drawPath(blackTri, Color(0xFF141414))
}

private fun DrawScope.drawFallbackFlag(code: String) {
    val hash = code.hashCode()
    val palette = listOf(
        Color(0xFF1D4E89),
        Color(0xFF0F6B63),
        Color(0xFF5B21B6),
        Color(0xFFB42318),
        Color(0xFF854D0E),
    )
    val base = palette[(hash and Int.MAX_VALUE) % palette.size]
    drawRect(base)
    drawCircle(Color.White.copy(alpha = 0.20f), radius = min(size.width, size.height) * 0.35f, center = center)
}

private fun DrawScope.drawFivePointStar(center: Offset, outerRadius: Float, color: Color) {
    val innerRadius = outerRadius * 0.40f
    val path = Path()
    for (i in 0 until 10) {
        val radius = if (i % 2 == 0) outerRadius else innerRadius
        val angle = -PI / 2.0 + i * (PI / 5.0)
        val x = center.x + (cos(angle) * radius).toFloat()
        val y = center.y + (sin(angle) * radius).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}
