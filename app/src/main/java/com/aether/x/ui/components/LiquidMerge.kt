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
 * Bentuk bersama panel dan kapsul. Keduanya digabung dengan smooth union: selama [blend] > 0
 * tepinya melebur menjadi satu siluet, seperti dua tetes cairan yang bersentuhan.
 */
private const val LIQUID_SHAPE = """
uniform shader content;
uniform float2 origin;
uniform float2 barCenter;
uniform float2 barHalf;
uniform float2 pillCenter;
uniform float2 pillHalf;
uniform float blend;
uniform float dp;
uniform float press;
uniform float rimAlpha;

float sdPill(float2 p, float2 c, float2 h) {
    float r = min(h.x, h.y);
    float2 q = abs(p - c) - (h - float2(r));
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float merged(float2 p) {
    float a = sdPill(p, barCenter, barHalf);
    float b = sdPill(p, pillCenter, pillHalf);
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
    float facing = dot(n, float2(-0.447, -0.894));
    return band * (0.30 + 0.70 * facing * facing);
}
"""

/** Kaca panel: latar buram yang dibiaskan di tepi siluet gabungan, tint, rim, dan bayangan. */
internal const val LIQUID_PANEL_SHADER = LIQUID_SHAPE + """
layout(color) uniform half4 tint;
layout(color) uniform half4 accent;
uniform float frost;
uniform float shadowAlpha;

half4 main(float2 coord) {
    float2 p = coord - origin;
    float d = merged(p);
    float shade = clamp(1.0 - max(d, 0.0) / (14.0 * dp), 0.0, 1.0);
    shade = shade * shade * shadowAlpha;
    float cover = clamp(0.5 - d, 0.0, 1.0);
    if (cover <= 0.0) return half4(0.0, 0.0, 0.0, half(shade));

    float2 n = mergedNormal(p);
    float2 src = coord - n * 22.0 * dp * bendAt(d, 18.0 * dp);
    float3 c = float3(content.eval(src).rgb);

    float y = clamp((p.y - barCenter.y) / (2.0 * barHalf.y) + 0.5, 0.0, 1.0);
    c = mix(c, float3(tint.rgb), clamp(float(tint.a) * mix(0.70, 1.15, y), 0.0, 1.0));

    // Kapsul diam: kaca buram beraksen. Memudar saat ditekan karena berubah menjadi lensa.
    float dPill = sdPill(p, pillCenter, pillHalf);
    float pill = clamp(0.5 - dPill, 0.0, 1.0) * float(accent.a);
    c = mix(c, float3(1.0), pill * frost);
    c = mix(c, float3(accent.rgb), pill * 0.14);
    c += rimAt(dPill, pillNormal(p)) * pill * rimAlpha * 0.6;

    c += rimAt(d, n) * rimAlpha;
    c = clamp(c, 0.0, 1.0);
    return half4(half3(c * cover), half(cover + shade * (1.0 - cover)));
}
"""

/**
 * Lensa kapsul. Diterapkan pada panel beserta ikonnya, jadi yang dibiaskan dan diperbesar adalah
 * isi yang sebenarnya. Dengan press = 0 hasilnya sama persis dengan masukan.
 */
internal const val LIQUID_LENS_SHADER = LIQUID_SHAPE + """
uniform float zoom;
uniform float lift;

half4 main(float2 coord) {
    half4 base = content.eval(coord);
    float2 p = coord - origin;
    float d = sdPill(p, pillCenter, pillHalf);
    float cover = clamp(0.5 - d, 0.0, 1.0);
    if (cover <= 0.0) return base;

    float2 n = pillNormal(p);
    float bend = bendAt(d, 16.0 * dp) * press;
    // Bias vertikal lebih lemah supaya label tidak ikut terpantul di tepi bawah kapsul.
    float2 src = pillCenter + (p - pillCenter) / mix(1.0, zoom, press) - n * float2(16.0, 7.0) * dp * bend + origin;
    float2 fringe = n * float2(3.5, 1.5) * dp * bend;
    half4 mid = content.eval(src);
    float3 c = float3(content.eval(src - fringe).r, mid.g, content.eval(src + fringe).b);
    float a = float(mid.a);

    // Tepi luar memakai siluet gabungan; garis kapsul di dalam panel hanya samar.
    float dm = merged(p);
    c += lift * press * a;
    c += rimAt(dm, mergedNormal(p)) * rimAlpha * press;
    c += rimAt(d, n) * rimAlpha * 0.45 * press * clamp(-dm / (4.0 * dp), 0.0, 1.0);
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
    val blend: Float,
    val press: Float,
    val rimAlpha: Float,
    val density: Float,
)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun RuntimeShader.setFrame(frame: LiquidMergeFrame, origin: Float) {
    setFloatUniform("origin", origin, origin)
    setFloatUniform("barCenter", frame.barCenter.x, frame.barCenter.y)
    setFloatUniform("barHalf", frame.barHalf.width, frame.barHalf.height)
    setFloatUniform("pillCenter", frame.pillCenter.x, frame.pillCenter.y)
    setFloatUniform("pillHalf", frame.pillHalf.width, frame.pillHalf.height)
    setFloatUniform("blend", frame.blend.coerceAtLeast(0.01f))
    setFloatUniform("dp", frame.density)
    setFloatUniform("press", frame.press)
    setFloatUniform("rimAlpha", frame.rimAlpha)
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
    zoom: Float,
    lift: Float,
): RenderEffect {
    shader.setFrame(frame, 0f)
    shader.setFloatUniform("zoom", zoom)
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
