// Shared by every material. View globals, set once per frame by KereScene:
//   0: water line on screen (0 bottom, 1 top), time in seconds, water tilt (slope), motion strength
//   1: water height, pace height, height of the plan band, mist
//   2: ripple centre x and z, ripple progress, ripple radius
//   3: light colour (linear) times strength, underwater light
highp float waterlineAt(highp float x) {
    highp vec4 g = getMaterialGlobal0();
    return g.x + 0.007 * sin(x * 7.0 + g.y * 2.1) + 0.004 * sin(x * 17.0 - g.y * 2.9);
}
float aboveWaterline() {
    highp vec3 v = getNormalizedViewportCoord();
    return step(waterlineAt(v.x), v.y);
}
// Positions and time need full precision: phones default to 16-bit floats in fragment shaders.
highp float hash13(highp vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}
highp float noise3(highp vec3 p) {
    highp vec3 i = floor(p);
    highp vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(hash13(i), hash13(i + vec3(1, 0, 0)), f.x),
            mix(hash13(i + vec3(0, 1, 0)), hash13(i + vec3(1, 1, 0)), f.x), f.y),
        mix(mix(hash13(i + vec3(0, 0, 1)), hash13(i + vec3(1, 0, 1)), f.x),
            mix(hash13(i + vec3(0, 1, 1)), hash13(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}
