package dev.dimvlachos.lab.core.presentation.components.peppersghost

// AGSL and SkSL. Lengths are in dp and pictures are read in their own pixels. The Kotlin reference
// in the tests works out the same scene.
internal const val PeppersGhostShaderSource =
    """
    uniform float2 size;
    uniform float density;
    uniform float horizon;
    uniform float focal;
    uniform float depth;
    uniform float phi;
    uniform float theta;
    // Sine and cosine of the photo's, the glass's and the reflection's angles.
    uniform float2 photo;
    uniform float2 glass;
    uniform float2 mirror;
    // How far down the glass reaches, and half its width.
    uniform float2 pane;
    uniform float light;
    uniform float ghost;
    uniform float solid;
    uniform float backdrop;
    uniform float wipe;
    // The chair on the floor (x, z), and how far its shadow reaches.
    uniform float3 place;
    uniform float homeReach;
    uniform float3 cloth0;
    uniform float3 sheen0;
    uniform float3 cloth1;
    uniform float3 sheen1;
    uniform float3 wall0;
    uniform float3 wall1;
    uniform float3 front;
    uniform float3 lamp;
    uniform float3 floorLamp;
    uniform shader studioPicture;
    uniform shader lampPicture;
    uniform shader sidePicture;
    uniform shader eveningPicture;
    uniform shader litPicture;

    const float2 sprite = float2(960.0, 883.0);
    const float2 home = float2(0.0, 2.9);
    const float3 wood = float3(0.17, 0.075, 0.034);
    const float3 glint = float3(1.0, 0.9, 0.75);
    const float3 window = float3(0.18, 0.27, 0.495);

    float3 tone(float3 c) {
        float3 x = c * 1.45;
        x = (x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14);
        return pow(clamp(x, 0.0, 1.0), float3(1.0 / 2.2));
    }

    // Where a ray from the eye meets a plane hinged along the top edge: (across, down, reach).
    float3 hinge(float2 q, float2 a) {
        float eye = size.y * 0.5;
        float dn = (q.y - eye) * a.x + depth * a.y;
        float k = (depth * a.y - eye * a.x) / dn;
        if (dn <= 0.0 || k <= 0.0) return float3(0.0, -1.0e4, 0.0);
        float2 centre = float2(size.x * 0.5, eye);
        float2 P = centre + (q - centre) * k;
        return float3(P.x, P.y * a.y + depth * (1.0 - k) * a.x, k);
    }

    float2 uvAt(float2 q, float2 at) {
        float m = focal / at.y;
        return float2(
            ((q.x - size.x * 0.5) / m - at.x + 0.62) / 1.24,
            (0.97 - (1.2 - (q.y - horizon) / m)) / 1.14);
    }

    bool inSprite(float2 u) {
        return u.x >= 0.0 && u.x <= 1.0 && u.y >= 0.0 && u.y <= 1.0;
    }

    float woodIn(float wooden, float alpha) {
        return alpha > 0.004 ? clamp(wooden / alpha, 0.0, 1.0) : 0.0;
    }

    float brushed(float2 u) {
        return smoothstep(0.0, 1.0, (wipe * 1.3 - (u.x * 0.8 + (1.0 - u.y) * 0.2)) / 0.3);
    }

    // The chair under the studio's lights, premultiplied.
    float4 studio(float2 u) {
        if (!inSprite(u)) return float4(0.0);
        float2 at = u * sprite;
        float3 t = studioPicture.eval(at).rgb;
        float m = t.b > 0.004 ? woodIn(lampPicture.eval(at).b, t.b) : 0.0;
        float diffuse = t.r * t.r * 2.0;
        float gloss = t.g * t.g * 2.0;
        float w = brushed(u);
        float3 cloth = mix(cloth0, cloth1, w);
        float3 pile = mix(sheen0, sheen1, w);
        return float4(
            mix(cloth * diffuse + pile * gloss, wood * diffuse * 1.15 + glint * gloss, m), t.b);
    }

    // The chair under the room's lights, premultiplied.
    float4 inRoom(float2 u) {
        float2 at = u * sprite;
        float3 t = studioPicture.eval(at).rgb;
        float3 b = lampPicture.eval(at).rgb;
        float3 c = sidePicture.eval(at).rgb;
        float m = woodIn(b.b, t.b);
        float2 raised = b.rg * b.rg * 2.0;
        float2 side = c.rg * c.rg * 2.0;
        float3 diffuse = front * raised.x + floorLamp * side.x * 0.8 + window * side.y * 0.6;
        float3 gloss = front * raised.y + floorLamp * side.x * 0.55 + window * side.y * 0.5;
        float w = brushed(u);
        float3 cloth = mix(cloth0, cloth1, w);
        float3 pile = mix(sheen0, sheen1, w);
        return float4(
            mix(cloth * diffuse + pile * gloss, wood * diffuse * 1.2 + lamp * raised.y, m), t.b);
    }

    // Shadow of the chair on the floor: the soft contact and four feet, and the lamp blocked by the
    // body, taken as discs held above the floor and seen from the lamp.
    float2 floorShade(float2 F, float2 at, float3 L) {
        float2 d = F - at;
        float contact = 0.92 * (1.0 - smoothstep(0.16, 0.66, length(d)));
        float2 e = d - float2(0.085909, 0.343030);
        float feet = exp(-dot(e, e) / 0.0016);
        e = d - float2(0.356814, -0.089070);
        feet = max(feet, exp(-dot(e, e) / 0.0016));
        e = d - float2(-0.346191, 0.072125);
        feet = max(feet, exp(-dot(e, e) / 0.0016));
        e = d - float2(-0.075286, -0.359975);
        feet = max(feet, exp(-dot(e, e) / 0.0016));
        float shadow = 0.0;
        for (int i = 0; i < 4; i++) {
            float h = 0.24 + 0.17 * float(i);
            float shift = i < 2 ? 0.0 : (i == 3 ? 1.25 : 0.6);
            float radius = i < 2 ? 0.44 : (i == 2 ? 0.37 : 0.24);
            float soft = 0.05 + h * 0.24;
            float2 Q = mix(F, L.xz, h / L.y) - at - float2(-0.10, 0.17) * shift;
            shadow = max(shadow, 1.0 - smoothstep(radius - soft, radius + soft, length(Q)));
        }
        return float2(max(contact, feet * 0.85), shadow);
    }

    float rounded(float2 e) {
        return length(max(e, float2(0.0))) + min(max(e.x, e.y), 0.0) - 14.0;
    }

    half4 main(float2 p) {
        float2 q = p / density;
        float pixel = 1.0 / density;
        float3 col = float3(0.0);
        float3 ph = hinge(q, photo);
        float pin = (1.0 - smoothstep(size.y - pixel, size.y + pixel, ph.y))
            * step(0.0, ph.y) * step(0.0, ph.x) * step(ph.x, size.x);
        if (phi < 0.002) pin = 1.0;

        if (pin < 1.0) {
            float3 gz = hinge(q, glass);
            float2 g = float2(gz.x - size.x * 0.5, gz.y);
            float pw = pixel / max(gz.z, 0.4);
            float gd = rounded(float2(abs(g.x) - pane.y, g.y - pane.x) + 14.0);
            if (gz.y < 0.0) gd = 1.0e3;
            float on = smoothstep(0.02, 0.16, theta);
            float inside = (1.0 - smoothstep(-pw, pw, gd)) * on;

            // The slab shifts the room a little, so lines break at its edge.
            float strip = inside * 5.0 * smoothstep(-9.0, -1.0, gd);
            float2 rq = q + float2(sign(g.x) * strip, -2.6 * glass.x * inside + strip);
            float2 roomAt = float2(
                ((rq.x - size.x * 0.5) / focal + 0.45) * (1009.0 / 0.9),
                ((rq.y - horizon) / focal + 0.45) * 1121.0);
            float3 A = eveningPicture.eval(roomAt).rgb;
            float3 B = litPicture.eval(roomAt).rgb;
            A = A * A * 2.0;
            B = B * B * 2.0;

            float2 fs = float2(0.0);
            if (solid > 0.0 && q.y > horizon + 4.0) {
                float fz = 1.2 * focal / (q.y - horizon);
                float2 F = float2((q.x - size.x * 0.5) * fz / focal, fz);
                float2 off = F - place.xy;
                if (dot(off, off) < place.z * place.z) {
                    fs = floorShade(F, place.xy, float3(-1.15, 2.05, 2.05))
                        * (1.0 - smoothstep(5.05, 5.2, fz));
                }
            }
            col = A * (1.0 - fs.x * 0.84 * solid) * (1.0 - fs.y * 0.35 * solid)
                + B * pow(light, 1.25) * 0.74
                    * (1.0 - fs.x * 0.85 * solid) * (1.0 - fs.y * 0.86 * solid);
            col *= mix(float3(1.0), float3(0.90, 0.935, 0.915), inside);

            float2 uc = uvAt(q, place.xy);
            float4 chair = float4(0.0);
            float gained = 0.0;
            if (solid > 0.0 && inSprite(uc)) {
                chair = inRoom(uc);
                // It gains weight from the feet up.
                gained = smoothstep(0.0, 1.0, solid * 1.55 - (1.0 - uc.y) * 0.55);
            }

            // The reflection: studio light added on top, once from each face of the glass.
            if (inside > 0.0) {
                float3 im = hinge(q, mirror);
                float up = smoothstep(-40.0, 20.0, im.y) * step(0.0, im.y);
                float3 wash = mix(wall0, float3(0.012), backdrop);
                float3 reflected = wash;
                if (solid < 1.0) {
                    float4 c1 = studio(uvAt(im.xy, place.xy));
                    float4 c2 = studio(uvAt(im.xy + float2(2.2, -3.6), place.xy));
                    // Faded over the last of the lift, so it doesn't vanish when no longer read.
                    float keep = 1.0 - smoothstep(0.9, 1.0, solid);
                    reflected += ((c1.rgb - c1.a * wash) * 0.8 + (c2.rgb - c2.a * wash) * 0.2)
                        * keep;
                }
                col += reflected * ghost * inside * up * (1.0 - gained * chair.a);
            }
            col = col * (1.0 - chair.a * gained) + chair.rgb * gained;

            // The glass itself: a slow streak as it turns, a bright ground edge, and the thickness
            // seen from below.
            float along = (g.x * 0.8 + g.y * 0.45) / size.y;
            float sw = (along - mix(-0.75, 0.30, theta / 0.785)) / 0.16;
            float s2 = (along - mix(-0.55, 0.47, theta / 0.785)) / 0.05;
            col += float3(0.80, 0.92, 0.95) * (0.030 * exp(-sw * sw) + 0.022 * exp(-s2 * s2))
                * inside * (1.0 - 0.92 * light);
            float rim = (gd + 2.2) / 1.5;
            float edge = gd <= 0.0 ? exp(-rim * rim) : 0.0;
            float bottom = smoothstep(pane.x - 40.0, pane.x - 4.0, g.y);
            col += float3(0.62, 0.86, 0.80) * edge * inside * mix(0.16, 0.40, bottom)
                * mix(1.0, 0.42, light);
            float under = rounded(
                float2(abs(g.x) - pane.y, g.y - 8.0 * glass.x - pane.x) + 14.0);
            float face = (1.0 - smoothstep(-0.5, 0.5, under)) * smoothstep(-0.5, 0.5, gd) * on
                * step(pane.x * 0.5, g.y);
            float shine = 0.5 + 0.5 * sin(g.x * 0.018 + theta * 5.0);
            float3 ec = float3(0.10, 0.24, 0.20)
                + float3(0.62, 0.86, 0.78) * (0.34 + 0.5 * shine * shine * shine) + col * 0.4;
            col = mix(col, ec * mix(0.8, 0.62, light), face * mix(0.86, 0.62, light));
            col *= 1.0 - 0.62 * (1.0 - smoothstep(18.0, 118.0, q.y)) * smoothstep(0.3, 1.3, phi);
            // A soft shade under the photo while it hangs in front.
            float hang = ph.y - size.y;
            col *= 1.0 - 0.42 * exp(-max(hang, 0.0) / 46.0) * step(0.0, hang)
                * smoothstep(0.0, 0.06, phi) * step(ph.z, 1.0) * step(0.01, ph.z);
        }

        if (pin > 0.0) {
            float2 s = phi < 0.002 ? q : ph.xy;
            float wl = horizon + 1.2 * focal / 4.4;
            float3 bg = mix(wall0, wall1, smoothstep(wl - 70.0, wl + 90.0, s.y));
            float2 vg = (s - float2(size.x * 0.40, size.y * 0.42)) / size.y;
            bg *= 1.10 - 0.34 * dot(vg, vg);
            if (s.y > horizon + 4.0) {
                float fz = 1.2 * focal / (s.y - horizon);
                float2 F = float2((s.x - size.x * 0.5) * fz / focal, fz);
                float2 off = F - home;
                if (dot(off, off) < homeReach * homeReach) {
                    float2 sh = floorShade(F, home, float3(-1.9, 3.0, 0.9));
                    float ff = 1.0 - smoothstep(3.6, 4.6, fz);
                    bg *= (1.0 - 0.60 * sh.x * ff) * (1.0 - 0.40 * sh.y * ff);
                }
            }
            bg = mix(bg, float3(0.012, 0.013, 0.012), backdrop * 0.94);
            float4 c = studio(uvAt(s, home));
            float3 pc = bg * (1.0 - c.a) + c.rgb;
            pc *= mix(1.0, 0.80, photo.x);
            pc += float3(0.5, 0.55, 0.5) * (1.0 - smoothstep(0.0, 2.2, size.y - s.y))
                * smoothstep(0.03, 0.2, phi);
            col = mix(col, pc, pin);
        }

        // Interleaved gradient noise, to keep the dark gradients from banding.
        float grain = fract(52.9829189 * fract(dot(p, float2(0.06711056, 0.00583715))));
        return half4(tone(col) + (grain - 0.5) / 200.0, 1.0);
    }
    """
