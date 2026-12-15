#version 150

uniform sampler2D SceneDepth;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    float sceneDepth = texelFetch(SceneDepth, pixel, 0).r;
    float visible = sceneDepth < 0.999999 ? 1.0 : 0.0;
    fragColor = vec4(visible, visible, visible, 1.0);
}
