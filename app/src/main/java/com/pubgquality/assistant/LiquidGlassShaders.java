package com.pubgquality.assistant;

/**
 * 液态玻璃折射着色器（AGSL）。
 *
 * <p>着色器源码来自 <a href="https://github.com/Kyant0/AndroidLiquidGlass">Kyant0/AndroidLiquidGlass</a>
 * 的 {@code backdrop/src/commonMain/kotlin/com/kyant/backdrop/internal/Shaders.kt}，
 * 版权归 Kyant 所有，遵循 Apache License 2.0 授权。本文件仅做 Java 侧搬运与调用适配。</p>
 *
 * <pre>
 * Copyright 2025 Kyant
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * </pre>
 */
public final class LiquidGlassShaders {

    private static final String ROUNDED_RECT_SDF =
        "float radiusAt(float2 centeredCoord, float4 radii) {\n"
            + "    if (centeredCoord.x >= 0.0) {\n"
            + "        if (centeredCoord.y <= 0.0) return radii.y;\n"
            + "        else return radii.z;\n"
            + "    } else {\n"
            + "        if (centeredCoord.y <= 0.0) return radii.x;\n"
            + "        else return radii.w;\n"
            + "    }\n"
            + "}\n"
            + "\n"
            + "float sdRoundedRect(float2 coord, float2 halfSize, float radius) {\n"
            + "    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n"
            + "    float outside = length(max(cornerCoord, 0.0)) - radius;\n"
            + "    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);\n"
            + "    return outside + inside;\n"
            + "}\n"
            + "\n"
            + "float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {\n"
            + "    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n"
            + "    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {\n"
            + "        return sign(coord) * normalize(max(cornerCoord, 0.0));\n"
            + "    } else {\n"
            + "        float gradX = step(cornerCoord.y, cornerCoord.x);\n"
            + "        return sign(coord) * float2(gradX, 1.0 - gradX);\n"
            + "    }\n"
            + "}\n";

    /** 圆角矩形折射 + 色散（Kyan0 backdrop 的 RoundedRectRefractionWithDispersion）。 */
    public static final String REFRACTION_DISPERSION =
        "uniform shader content;\n"
            + "\n"
            + "uniform float2 size;\n"
            + "uniform float2 offset;\n"
            + "uniform float4 cornerRadii;\n"
            + "uniform float refractionHeight;\n"
            + "uniform float refractionAmount;\n"
            + "uniform float depthEffect;\n"
            + "uniform float chromaticAberration;\n"
            + "\n"
            + ROUNDED_RECT_SDF
            + "\n"
            + "float circleMap(float x) {\n"
            + "    return 1.0 - sqrt(1.0 - x * x);\n"
            + "}\n"
            + "\n"
            + "half4 main(float2 coord) {\n"
            + "    float2 halfSize = size * 0.5;\n"
            + "    float2 centeredCoord = (coord + offset) - halfSize;\n"
            + "    float radius = radiusAt(centeredCoord, cornerRadii);\n"
            + "\n"
            + "    float sd = sdRoundedRect(centeredCoord, halfSize, radius);\n"
            + "    if (-sd >= refractionHeight) {\n"
            + "        return content.eval(coord);\n"
            + "    }\n"
            + "    sd = min(sd, 0.0);\n"
            + "\n"
            + "    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;\n"
            + "    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));\n"
            + "    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius)\n"
            + "        + depthEffect * normalize(centeredCoord));\n"
            + "\n"
            + "    float2 refractedCoord = coord + d * grad;\n"
            + "    float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));\n"
            + "    float2 dispersedCoord = d * grad * dispersionIntensity;\n"
            + "\n"
            + "    half4 color = half4(0.0);\n"
            + "\n"
            + "    half4 red = content.eval(refractedCoord + dispersedCoord);\n"
            + "    color.r += red.r / 3.5;\n"
            + "    color.a += red.a / 7.0;\n"
            + "\n"
            + "    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));\n"
            + "    color.r += orange.r / 3.5;\n"
            + "    color.g += orange.g / 7.0;\n"
            + "    color.a += orange.a / 7.0;\n"
            + "\n"
            + "    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));\n"
            + "    color.r += yellow.r / 3.5;\n"
            + "    color.g += yellow.g / 3.5;\n"
            + "    color.a += yellow.a / 7.0;\n"
            + "\n"
            + "    half4 green = content.eval(refractedCoord);\n"
            + "    color.g += green.g / 3.5;\n"
            + "    color.a += green.a / 7.0;\n"
            + "\n"
            + "    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));\n"
            + "    color.g += cyan.g / 3.5;\n"
            + "    color.b += cyan.b / 3.0;\n"
            + "    color.a += cyan.a / 7.0;\n"
            + "\n"
            + "    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));\n"
            + "    color.b += blue.b / 3.0;\n"
            + "    color.a += blue.a / 7.0;\n"
            + "\n"
            + "    half4 purple = content.eval(refractedCoord - dispersedCoord);\n"
            + "    color.r += purple.r / 7.0;\n"
            + "    color.b += purple.b / 3.0;\n"
            + "    color.a += purple.a / 7.0;\n"
            + "\n"
            + "    return color;\n"
            + "}\n";

    /** 角度高光（对应 backdrop 的 DefaultHighlightShaderString）。 */
    public static final String HIGHLIGHT =
        "uniform float2 size;"
            + "uniform float4 cornerRadii;"
            + "layout(color) uniform half4 color;"
            + "uniform float angle;"
            + "uniform float falloff;"
            + ROUNDED_RECT_SDF
            + "half4 main(float2 coord) {"
            + "    float2 halfSize = size * 0.5;"
            + "    float2 centeredCoord = coord - halfSize;"
            + "    float radius = radiusAt(centeredCoord, cornerRadii);"
            + "    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));"
            + "    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);"
            + "    float2 normal = float2(cos(angle), sin(angle));"
            + "    float d = dot(grad, normal);"
            + "    float intensity = pow(abs(d), falloff);"
            + "    return color * intensity;"
            + "}";
    private LiquidGlassShaders() {
    }
}
