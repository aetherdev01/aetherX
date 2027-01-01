package com.aether.x.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/** Shader penyatuan memakai RuntimeShader, yang baru ada sejak Android 13. */
internal val liquidMergeSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/**
 * Bentuk bersama. Panel melebur (smooth union) dengan tetes cairan `backHalf` yang berada di
 * BELAKANG kapsul. Kapsulnya sendiri (`pillHalf`) selalu utuh dan berada paling depan.
 */
private const val LIQUID_SHAPE = """
uniform shader content;
uniform float2 origin;
uniform float2 barCenter;
uniform float2 barHalf;
uniform float2 pillCenter;
uniform float2 pillHalf;
uniform float2 backHalf;
uniform float blend;
uniform float dp;
uniform float press;
uniform float rimAlpha;
uniform float2 light;

float sdPill(float2 p, float2 c, float2 h) {
    float r = min(h.x, h.y);
    float2 q = abs(p - c) - (h - float2(r));
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float merged(float2 p) {
    float a = sdPill(p, barCenter, barHalf);
    float b = sdPill(p, pillCenter, backHalf);
    float h = max(blend - abs(a - b), 0.0) / blend;
    return min(a, b) - h * h * blend * 0.25;
}

float2 mergedNormal(float2 p) {
    float2 g = float2(
        merged(p + float2(1.0, 0.0)) - merged(p - float2(1.0, 0.0)),
        merged(p + float2(0.0, 1.0)) - merged(p - float2(0.0, 1.0)));
    return g / max(length(g), 0.0001);
}

float2 pillNormal(float2 p) {
    float2 g = float2(
        sdPill(p + float2(1.0, 0.0), pillCenter, pillHalf) - sdPill(p - float2(1.0, 0.0), pillCenter, pillHalf),
        sdPill(p + float2(0.0, 1.0), pillCenter, pillHalf) - sdPill(p - float2(0.0, 1.0), pillCenter, pillHalf));
    return g / max(length(g), 0.0001);
}

float bendAt(float d, float depth) {
    float e = clamp(1.0 + d / depth, 0.0, 1.0);
    return 1.0 - sqrt(max(1.0 - e * e, 0.0));
}

float rimAt(float d, float2 n) {
    float band = clamp(1.0 - abs(d + 0.7 * dp) / (0.8 * dp), 0.0, 1.0);
    // Sisi yang menghadap cahaya paling terang; sisi seberangnya memantulkan lebih lemah.
    float facing = dot(n, light);
    return band * (0.28 + facing * facing * (facing > 0.0 ? 0.85 : 0.50));
}
"""

/** Lapisan belakang: panel dengan tonjolan cairnya, ditambah alas bening di bawah kapsul. */
internal const val LIQUID_PANEL_SHADER = LIQUID_SHAPE + """
layout(color) uniform half4 tint;
layout(color) uniform half4 accent;
uniform float frost;
uniform float shadowAlpha;

// Blur khusus area kapsul. Sudut awal diacak per piksel supaya tidak terlihat bergaris.
float3 frosted(float2 coord, float radius) {
    float a = fract(52.9829189 * fract(dot(coord, float2(0.06711056, 0.00583715)))) * 6.2831853;
    float2 dir = float2(cos(a), sin(a));
    float3 sum = float3(0.0);
    float total = 0.0;
    for (int i = 0; i < 32; i++) {
        float t = (float(i) + 0.5) / 32.0;
        float w = exp(-2.0 * t);
        sum += float3(content.eval(coord + dir * sqrt(t) * radius).rgb) * w;
        total += w;
        dir = float2(dir.x * -0.7373688 - dir.y * 0.6754903, dir.x * 0.6754903 + dir.y * -0.7373688);
    }
    return sum / total;
}

half4 main(float2 coord) {
    float2 p = coord - origin;
    float d = merged(p);
    float dPill = sdPill(p, pillCenter, pillHalf);
    float dAll = min(d, dPill);
    float shade = clamp(1.0 - max(dAll, 0.0) / (14.0 * dp), 0.0, 1.0);
    shade = shade * shade * shadowAlpha;
    float cover = clamp(0.5 - dAll, 0.0, 1.0);
    if (cover <= 0.0) return half4(0.0, 0.0, 0.0, half(shade));
    float panel = clamp(0.5 - d, 0.0, 1.0);

    float2 n = mergedNormal(p);
    // Panel: lensa bening tanpa blur, membias di tepi dengan sedikit pemisahan warna.
    float bend = bendAt(d, 18.0 * dp) * panel;
    float2 src = coord - n * 22.0 * dp * bend;
    float2 fringe = n * 2.0 * dp * bend;
    float3 c = float3(content.eval(src - fringe).r, content.eval(src).g, content.eval(src + fringe).b);

    // Kapsul diam: satu-satunya bagian yang blur. Menjernih saat ditekan karena berubah menjadi lensa.
    float pill = clamp(0.5 - dPill, 0.0, 1.0) * float(accent.a);
    if (pill > 0.0) c = mix(c, frosted(coord, 18.0 * dp * float(accent.a)), pill);

    float y = clamp((p.y - barCenter.y) / (2.0 * barHalf.y) + 0.5, 0.0, 1.0);
    c = mix(c, float3(tint.rgb), clamp(float(tint.a) * mix(0.70, 1.15, y), 0.0, 1.0) * panel);

    c = mix(c, float3(1.0), pill * frost);
    c = mix(c, float3(accent.rgb), pill * 0.14);
    c += rimAt(dPill, pillNormal(p)) * pill * rimAlpha * 0.6;

    c += rimAt(d, n) * rimAlpha;
    c = clamp(c, 0.0, 1.0);
    return half4(half3(c * cover), half(cover + shade * (1.0 - cover)));
}
"""

/**
 * Lapisan depan: kapsul kaca utuh dengan rim dan bayangannya sendiri. Diterapkan pada panel beserta ikonnya, jadi yang dibiaskan adalah
 * isi yang sebenarnya. Dengan press = 0 hasilnya sama persis dengan masukan.
 */
internal const val LIQUID_LENS_SHADER = LIQUID_SHAPE + """
uniform float lift;

half4 main(float2 coord) {
    half4 base = content.eval(coord);
    float2 p = coord - origin;
    float d = sdPill(p, pillCenter, pillHalf);
    float cover = clamp(0.5 - d, 0.0, 1.0);
    if (cover <= 0.0) {
        // Bayangan kapsul jatuh ke panel di belakangnya.
        float shade = clamp(1.0 - d / (9.0 * dp), 0.0, 1.0);
        return half4(base.rgb * half(1.0 - shade * shade * 0.22 * press), base.a);
    }

    float2 n = pillNormal(p);
    float bend = bendAt(d, 6.0 * dp) * press;
    // Bias vertikal lebih lemah supaya label tidak ikut terpantul di tepi bawah kapsul.
    float2 src = p - n * float2(9.0, 4.0) * dp * bend + origin;
    float2 fringe = n * float2(2.0, 0.8) * dp * bend;
    half4 mid = content.eval(src);
    float3 c = float3(content.eval(src - fringe).r, mid.g, content.eval(src + fringe).b);
    float a = float(mid.a);

    // Rim mengelilingi seluruh kapsul; tepi panel hanya terlihat sebagai bayangan bias di dalamnya.
    c += lift * press * a;
    c += bendAt(d, 8.0 * dp) * rimAlpha * 0.25 * press;
    c += (rimAt(d, n) + 0.15) * step(-1.5 * dp, d) * rimAlpha * 1.3 * press;
    // Kilau pantulan yang berpindah mengikuti kemiringan HP.
    c += pow(max(dot(n, light), 0.0), 5.0) * bendAt(d, 10.0 * dp) * rimAlpha * 0.9 * press;
    c = clamp(c, 0.0, a);
    return mix(base, half4(half3(c), half(a)), half(cover));
}
"""

/** Geometri panel dan kapsul dalam px, relatif terhadap kotak gambar yang sudah diberi margin. */
internal class LiquidMergeFrame(
    val barCenter: Offset,
    val barHalf: Size,
    val pillCenter: Offset,
    val pillHalf: Size,
    /** Tetes cairan panel di belakang kapsul; lebih kecil supaya kapsul tetap di depan. */
    val backHalf: Size,
    val blend: Float,
    val press: Float,
    val rimAlpha: Float,
    /** Arah datang cahaya, panjang 1. */
    val light: Offset,
    val density: Float,
)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun RuntimeShader.setFrame(frame: LiquidMergeFrame, origin: Float) {
    setFloatUniform("origin", origin, origin)
    setFloatUniform("barCenter", frame.barCenter.x, frame.barCenter.y)
    setFloatUniform("barHalf", frame.barHalf.width, frame.barHalf.height)
    setFloatUniform("pillCenter", frame.pillCenter.x, frame.pillCenter.y)
    setFloatUniform("pillHalf", frame.pillHalf.width, frame.pillHalf.height)
    setFloatUniform("backHalf", frame.backHalf.width, frame.backHalf.height)
    setFloatUniform("blend", frame.blend.coerceAtLeast(0.01f))
    setFloatUniform("dp", frame.density)
    setFloatUniform("press", frame.press)
    setFloatUniform("rimAlpha", frame.rimAlpha)
    setFloatUniform("light", frame.light.x, frame.light.y)
}

/** [origin] adalah padding yang ditambahkan Backdrop di sekeliling layer-nya. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun liquidPanelEffect(
    shader: RuntimeShader,
    frame: LiquidMergeFrame,
    origin: Float,
    tint: Color,
    accent: Color,
    frost: Float,
    shadowAlpha: Float,
): RenderEffect {
    shader.setFrame(frame, origin)
    shader.setColorUniform("tint", tint.toArgb())
    shader.setColorUniform("accent", accent.toArgb())
    shader.setFloatUniform("frost", frost)
    shader.setFloatUniform("shadowAlpha", shadowAlpha)
    return RenderEffect.createRuntimeShaderEffect(shader, "content")
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun liquidLensEffect(
    shader: RuntimeShader,
    frame: LiquidMergeFrame,
    lift: Float,
): RenderEffect {
    shader.setFrame(frame, 0f)
    shader.setFloatUniform("lift", lift)
    return RenderEffect.createRuntimeShaderEffect(shader, "content")
}

/**
 * Tombol geser sakelar dan slider. Saat ditekan ia membesar melewati jalurnya dan menjadi kaca;
 * alasnya sewarna jalur ([body]) sehingga tonjolannya terlihat menyatu dengan jalur.
 */
internal fun DrawScope.drawLiquidThumb(center: Offset, thumb: Size, body: Color, solid: Color, press: Float) {
    val p = press.coerceIn(0f, 1f)
    val topLeft = Offset(center.x - thumb.width / 2f, center.y - thumb.height / 2f)
    val radius = CornerRadius(minOf(thumb.width, thumb.height) / 2f)
    if (p > 0f) drawRoundRect(body, topLeft, thumb, radius)
    drawRoundRect(solid.copy(alpha = solid.alpha * (1f - 0.72f * p)), topLeft, thumb, radius)
    if (p > 0f) {
        val stroke = 1.dp.toPx()
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.75f * p), Color.White.copy(alpha = 0.12f * p), Color.White.copy(alpha = 0.4f * p)),
                startY = topLeft.y,
                endY = topLeft.y + thumb.height,
            ),
            topLeft = topLeft + Offset(stroke / 2f, stroke / 2f),
            size = Size(thumb.width - stroke, thumb.height - stroke),
            cornerRadius = radius,
            style = Stroke(stroke),
        )
    }
}
