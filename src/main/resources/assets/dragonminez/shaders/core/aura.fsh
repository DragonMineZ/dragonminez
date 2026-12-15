#version 150

in vec2 v_texCoord;
out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D SkyVisibility;
uniform float speed;
uniform float alp1;
uniform float bloomMode;
uniform float MaskSky;

uniform vec4 color1;
uniform vec4 color2;
uniform vec4 color3;
uniform vec4 color4;

const float frameWidth = 1.0 / 4.0;
const float thresholds[4] = float[](0.0, 0.5, 0.7, 0.97);

vec4 adjustColor(vec4 colorTex) {
    vec3 newColor = vec3(0.0);
    float alphaOut = 0.0;
    float intensity = colorTex.r;

    if (intensity >= thresholds[3]) {
        newColor = color1.rgb;
        alphaOut = color1.a;
    } else if (intensity >= thresholds[2]) {
        newColor = color2.rgb;
        alphaOut = color2.a;
    } else if (intensity > thresholds[1]) {
        newColor = color3.rgb;
        alphaOut = color3.a;
    } else if (intensity > 0.0) {
        newColor = color4.rgb;
        alphaOut = color4.a;
    }

    return vec4(newColor, alphaOut * intensity);
}

void main() {
    if (MaskSky > 0.5) {
        float visible = texelFetch(SkyVisibility, ivec2(gl_FragCoord.xy), 0).r;
        if (visible < 0.5) discard;
    }
    // Aislar índices de los frames
    float currentFrameIdx = floor(mod(speed, 4.0));
    float nextFrameIdx = floor(mod(speed + 1.0, 4.0));

    // Calcular UV offset para el spritesheet (1 fila x 4 columnas)
    vec2 currentUV = vec2((v_texCoord.x * frameWidth) + (currentFrameIdx * frameWidth), v_texCoord.y);
    vec2 nextUV = vec2((v_texCoord.x * frameWidth) + (nextFrameIdx * frameWidth), v_texCoord.y);

    // Mapear gradientes
    vec4 currentTex = texture(Sampler0, currentUV);
    vec4 nextTex = texture(Sampler0, nextUV);

    vec4 currentFrameColor = adjustColor(currentTex);
    vec4 nextFrameColor = adjustColor(nextTex);

    // Interpolación suave tipo DBKakarot
    vec4 finalColor = mix(currentFrameColor, nextFrameColor, fract(speed));

    if (finalColor.a < 0.01 || alp1 < 0.01) {
        discard;
    }

    // Pasada de bloom: solo escribe el brillo que la cadena de post va a desenfocar. El calor de
    // la banda manda, asi el nucleo casi blanco brilla y los hilos exteriores casi no, de modo
    // que el aura conserva su silueta en vez de volverse una mancha.
    if (bloomMode > 0.5) {
        float intensity = mix(currentTex.r, nextTex.r, fract(speed));
        float heat = smoothstep(thresholds[1], thresholds[3], intensity);
        fragColor = vec4(finalColor.rgb, finalColor.a * alp1 * (0.30 + 0.70 * heat));
        return;
    }

    fragColor = vec4(finalColor.rgb, finalColor.a * alp1);
}
