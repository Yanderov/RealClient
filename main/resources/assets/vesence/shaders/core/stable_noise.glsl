#ifndef PHOBIA_STABLE_NOISE_GLSL
#define PHOBIA_STABLE_NOISE_GLSL

// Hash lattice corners with integer operations. Floating point fract/sin hashes
// amplify backend rounding/contraction differences into seams between cells.
uint phobiaHashMix(uint h) {
    h = (h ^ (h >> 16u)) * 0x7feb352du;
    h = (h ^ (h >> 15u)) * 0x846ca68bu;
    return h ^ (h >> 16u);
}
uint phobiaHashBits(vec3 p) {
    // Canonicalise signed zero so neighbouring cells share the same corner.
    uvec3 v = floatBitsToUint(p + vec3(0.0));
    v = ((v >> 16u) ^ v) * 0x45d9f3bu;
    v = ((v >> 16u) ^ v) * 0x45d9f3bu;
    return phobiaHashMix(v.x ^ (v.y * 0x9e3779b9u) ^ (v.z * 0x85ebca6bu));
}
float phobiaHashUnit(uint h) { return float(h >> 8u) * (1.0 / 16777216.0); }
float phobiaHash(vec3 p) { return phobiaHashUnit(phobiaHashBits(p)); }
float phobiaHash(vec2 p) { return phobiaHash(vec3(p, 0.0)); }
float phobiaHash(float p) { return phobiaHash(vec3(p, 0.0, 0.0)); }
vec2 phobiaHash2(vec2 p) {
    uint h = phobiaHashBits(vec3(p, 0.0));
    return vec2(phobiaHashUnit(h), phobiaHashUnit(phobiaHashMix(h ^ 0x68bc21ebu)));
}
vec3 phobiaHash3(vec3 p) {
    uint h = phobiaHashBits(p);
    return vec3(phobiaHashUnit(h), phobiaHashUnit(phobiaHashMix(h ^ 0x68bc21ebu)),
                phobiaHashUnit(phobiaHashMix(h ^ 0x02e5be93u)));
}
#endif
