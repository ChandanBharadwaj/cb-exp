// Slow water, one ripple and a slight tilt, in metres. Used by both shader stages.
highp float waterHeight(highp vec2 p) {
    highp vec4 g0 = getMaterialGlobal0();
    highp vec4 ripple = getMaterialGlobal2();
    highp float t = g0.y;
    highp float h = 0.0055 * sin(p.x * 2.1 + t * 0.9) + 0.004 * sin(p.y * 2.9 - t * 1.1 + p.x);
    h += 0.0025 * sin(p.x * 6.3 - p.y * 4.1 + t * 1.7);
    h *= g0.w;
    highp float d = distance(p, ripple.xy);
    highp float front = ripple.z * ripple.w;
    highp float ring = exp(-pow((d - front) * 7.0, 2.0)) * sin((d - front) * 26.0);
    h += 0.030 * ring * (1.0 - ripple.z) * step(0.0001, ripple.z);
    return h + g0.z * p.x;
}
highp vec3 waterNormal(highp vec2 p) {
    highp float e = 0.012;
    highp float h = waterHeight(p);
    return normalize(vec3(h - waterHeight(p + vec2(e, 0.0)), e, h - waterHeight(p + vec2(0.0, e))));
}
