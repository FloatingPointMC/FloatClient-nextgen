// Signed distance in the same units as size. Coverage stays inside the
// quad, including on very thin tracks and fractional GUI scales.
float roundedDistance(vec2 uv, vec2 size, float radius) {
    vec2 q = abs(uv - 0.5) * size - size * 0.5 + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

float roundedCoverage(float d) {
    return 1.0 - smoothstep(-max(fwidth(d), 0.0001), 0.0, d);
}
