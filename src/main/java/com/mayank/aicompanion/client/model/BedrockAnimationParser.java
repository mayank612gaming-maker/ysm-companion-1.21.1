package com.mayank.aicompanion.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * V3.1.0 Full Bedrock & Yes Steve Model (.animation.json) Keyframe + Molang Animator.
 * Supports:
 * - Numeric AND live Molang string expressions on every axis of rotation, position, and scale
 * - Scalar scale ("scale": 0 or "scale": "1-v.roaming.a") AND 3-axis scale arrays
 * - Catmull-Rom / "post" keyframe objects used by YSM animations
 * - Parallel clips (pre_parallel0..7, parallel0..7) for ear twitches, blinking, eye look, and prop hiding!
 */
public class BedrockAnimationParser {

    public static class ExprVal {
        public final float constant;
        public final @Nullable String expr;

        public ExprVal(float constant) {
            this.constant = constant;
            this.expr = null;
        }

        public ExprVal(String expr) {
            this.constant = 0.0F;
            this.expr = expr;
        }

        public float eval(MolangEvaluator.Context ctx) {
            return expr != null ? MolangEvaluator.eval(expr, ctx) : constant;
        }
    }

    public static class Keyframe {
        public final float time;
        public final ExprVal x, y, z;

        public Keyframe(float time, ExprVal x, ExprVal y, ExprVal z) {
            this.time = time;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    public static class BoneTrack {
        public final String boneNameLower;
        public final List<Keyframe> rotations = new ArrayList<>();
        public final List<Keyframe> positions = new ArrayList<>();
        public final List<Keyframe> scales = new ArrayList<>();

        public BoneTrack(String boneNameLower) {
            this.boneNameLower = boneNameLower;
        }
    }

    public static class AnimationClip {
        public final String name;
        public final boolean loop;
        public final boolean holdOnLast;
        public final float length;
        public final Map<String, BoneTrack> tracks = new LinkedHashMap<>();

        public AnimationClip(String name, boolean loop, boolean holdOnLast, float length) {
            this.name = name;
            this.loop = loop;
            this.holdOnLast = holdOnLast;
            this.length = Math.max(0.05F, length);
        }
    }

    public static class AnimationSet {
        public final Map<String, AnimationClip> clips = new LinkedHashMap<>();

        @Nullable
        public AnimationClip findClip(String... names) {
            for (String n : names) {
                String low = n.toLowerCase(Locale.ROOT);
                if (clips.containsKey(low)) return clips.get(low);
                for (Map.Entry<String, AnimationClip> e : clips.entrySet()) {
                    if (e.getKey().endsWith("." + low) || e.getKey().endsWith("_" + low)) {
                        return e.getValue();
                    }
                }
            }
            return null;
        }
    }

    public static AnimationSet parse(String jsonText) {
        AnimationSet set = new AnimationSet();
        try {
            JsonElement rootEl = JsonParser.parseString(jsonText);
            if (!rootEl.isJsonObject()) return set;
            JsonObject root = rootEl.getAsJsonObject();
            if (!root.has("animations") || !root.get("animations").isJsonObject()) return set;

            JsonObject animsObj = root.getAsJsonObject("animations");
            for (Map.Entry<String, JsonElement> e : animsObj.entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                JsonObject ao = e.getValue().getAsJsonObject();
                String clipName = e.getKey().toLowerCase(Locale.ROOT);

                boolean loop = true;
                boolean holdOnLast = false;
                if (ao.has("loop") && ao.get("loop").isJsonPrimitive()) {
                    String ls = ao.get("loop").getAsString().toLowerCase(Locale.ROOT);
                    if (ls.equals("false")) {
                        loop = false;
                    } else if (ls.equals("hold_on_last_frame")) {
                        loop = false;
                        holdOnLast = true;
                    }
                }

                float length = (ao.has("animation_length") && ao.get("animation_length").isJsonPrimitive())
                        ? ao.get("animation_length").getAsFloat() : 1.0F;

                AnimationClip clip = new AnimationClip(clipName, loop, holdOnLast, length);
                if (ao.has("bones") && ao.get("bones").isJsonObject()) {
                    JsonObject bonesObj = ao.getAsJsonObject("bones");
                    for (Map.Entry<String, JsonElement> be : bonesObj.entrySet()) {
                        if (!be.getValue().isJsonObject()) continue;
                        JsonObject bo = be.getValue().getAsJsonObject();
                        BoneTrack track = new BoneTrack(be.getKey().toLowerCase(Locale.ROOT));
                        parseChannel(bo.get("rotation"), track.rotations, false);
                        parseChannel(bo.get("position"), track.positions, false);
                        parseChannel(bo.get("scale"), track.scales, true);
                        clip.tracks.put(track.boneNameLower, track);
                    }
                }
                set.clips.put(clipName, clip);
            }
        } catch (Throwable ignored) {
        }
        return set;
    }

    private static void parseChannel(@Nullable JsonElement el, List<Keyframe> out, boolean allowScalar) {
        if (el == null) return;
        if (el.isJsonPrimitive()) {
            if (allowScalar) {
                ExprVal v = parseExpr(el);
                out.add(new Keyframe(0.0F, v, v, v));
            }
            return;
        }
        if (el.isJsonArray()) {
            ExprVal[] v = parseVec3(el);
            if (v != null) out.add(new Keyframe(0.0F, v[0], v[1], v[2]));
            return;
        }
        if (el.isJsonObject()) {
            for (Map.Entry<String, JsonElement> ke : el.getAsJsonObject().entrySet()) {
                try {
                    float t = Float.parseFloat(ke.getKey());
                    JsonElement valEl = ke.getValue();
                    if (valEl.isJsonObject()) {
                        JsonObject obj = valEl.getAsJsonObject();
                        if (obj.has("post")) valEl = obj.get("post");
                        else if (obj.has("vector")) valEl = obj.get("vector");
                    }
                    if (valEl.isJsonPrimitive() && allowScalar) {
                        ExprVal v = parseExpr(valEl);
                        out.add(new Keyframe(t, v, v, v));
                    } else {
                        ExprVal[] v = parseVec3(valEl);
                        if (v != null) out.add(new Keyframe(t, v[0], v[1], v[2]));
                    }
                } catch (Throwable ignored) {
                }
            }
            out.sort(Comparator.comparingDouble(k -> k.time));
        }
    }

    @Nullable
    private static ExprVal[] parseVec3(@Nullable JsonElement el) {
        if (el == null || !el.isJsonArray()) return null;
        JsonArray arr = el.getAsJsonArray();
        if (arr.size() < 3) return null;
        return new ExprVal[]{
                parseExpr(arr.get(0)),
                parseExpr(arr.get(1)),
                parseExpr(arr.get(2))
        };
    }

    private static ExprVal parseExpr(JsonElement el) {
        if (el != null && el.isJsonPrimitive()) {
            if (el.getAsJsonPrimitive().isNumber()) {
                return new ExprVal(el.getAsFloat());
            }
            String s = el.getAsString().trim();
            try {
                return new ExprVal(Float.parseFloat(s));
            } catch (NumberFormatException ignored) {
                return new ExprVal(s);
            }
        }
        return new ExprVal(0.0F);
    }

    public static void applyClip(BedrockGeometryParser.ParsedModel model, AnimationClip clip,
                                 float timeSeconds, float weight, MolangEvaluator.Context ctx) {
        float t = clip.loop ? (timeSeconds % clip.length) : Math.min(timeSeconds, clip.length);
        if (t < 0) t += clip.length;
        ctx.animTime = t;

        for (BoneTrack track : clip.tracks.values()) {
            BedrockGeometryParser.BoneNode bone = model.bonesByLowerName.get(track.boneNameLower);
            if (bone == null) continue;

            if (!track.rotations.isEmpty()) {
                float[] rot = sample(track.rotations, t, ctx);
                bone.pitch += (float) Math.toRadians(rot[0]) * weight;
                bone.yaw += (float) Math.toRadians(rot[1]) * weight;
                bone.roll += (float) Math.toRadians(rot[2]) * weight;
            }
            if (!track.positions.isEmpty()) {
                float[] pos = sample(track.positions, t, ctx);
                bone.pivotX += pos[0] * weight;
                bone.pivotY -= pos[1] * weight; // Bedrock +Y is UP, Java ModelPart +Y is DOWN
                bone.pivotZ += pos[2] * weight;
            }
            if (!track.scales.isEmpty()) {
                float[] sc = sample(track.scales, t, ctx);
                bone.xScale *= (1.0F + (sc[0] - 1.0F) * weight);
                bone.yScale *= (1.0F + (sc[1] - 1.0F) * weight);
                bone.zScale *= (1.0F + (sc[2] - 1.0F) * weight);
            }
        }
    }

    /**
     * Applies YSM's parallel background animations (ear twitches, eye blinking, eye look, hiding extra props).
     */
    public static void applyYsmParallels(BedrockGeometryParser.ParsedModel model, AnimationSet anims,
                                         float ageSec, MolangEvaluator.Context ctx) {
        String[] parallelNames = {
                "pre_parallel0", "pre_parallel1", "pre_parallel2", "pre_parallel3",
                "pre_parallel4", "pre_parallel5", "pre_parallel6", "pre_parallel7",
                "parallel0", "parallel1", "parallel2", "parallel3",
                "parallel4", "parallel5", "parallel6", "parallel7"
        };
        for (String name : parallelNames) {
            AnimationClip clip = anims.clips.get(name);
            if (clip != null && !clip.tracks.isEmpty()) {
                applyClip(model, clip, ageSec, 1.0F, ctx);
            }
        }

        // Extra safety guard: ALWAYS hide YSM GUI-only frame/curtain/backdrop bones
        String[] guiOnlyBones = {
                "gui", "background", "background1", "backgrounds",
                "white_curtain", "curtain", "ysmglowbackground", "ysmglowbiankuang"
        };
        for (String guiBone : guiOnlyBones) {
            BedrockGeometryParser.BoneNode node = model.bonesByLowerName.get(guiBone);
            if (node != null) {
                node.xScale = 0.0F;
                node.yScale = 0.0F;
                node.zScale = 0.0F;
            }
        }
    }

    public static void applyProceduralFallback(BedrockGeometryParser.ParsedModel model,
                                               String state, float ageSec, float limbPos, float limbSpeed) {
        BedrockGeometryParser.BoneNode body = model.findBone("UpBody", "Body", "Waist", "Torso");
        BedrockGeometryParser.BoneNode rArm = model.findBone("RightArm", "right_arm", "ArmRight");
        BedrockGeometryParser.BoneNode lArm = model.findBone("LeftArm", "left_arm", "ArmLeft");
        BedrockGeometryParser.BoneNode rLeg = model.findBone("RightLeg", "right_leg", "LegRight");
        BedrockGeometryParser.BoneNode lLeg = model.findBone("LeftLeg", "left_leg", "LegLeft");
        BedrockGeometryParser.BoneNode tail = model.findBone("Tail", "TailBase", "tail");

        float breath = (float) Math.sin(ageSec * 2.2F);
        switch (state) {
            case "walk", "run" -> {
                float amp = state.equals("run") ? 0.95F : 0.65F;
                float sw = (float) Math.cos(limbPos * 0.6662F) * amp * Math.max(0.35F, limbSpeed);
                if (rLeg != null) rLeg.pitch += sw;
                if (lLeg != null) lLeg.pitch -= sw;
                if (rArm != null) rArm.pitch -= sw * 0.85F;
                if (lArm != null) lArm.pitch += sw * 0.85F;
                if (body != null && state.equals("run")) body.pitch += 0.22F;
                if (tail != null) tail.yaw += (float) Math.sin(ageSec * 9.0F) * 0.45F;
            }
            case "jump" -> {
                if (rLeg != null) rLeg.pitch -= 0.35F;
                if (lLeg != null) lLeg.pitch += 0.30F;
                if (rArm != null) { rArm.pitch -= 0.4F; rArm.roll += 0.3F; }
                if (lArm != null) { lArm.pitch -= 0.4F; lArm.roll -= 0.3F; }
            }
            case "swing_hand", "attack", "mine" -> {
                float swing = (float) Math.sin(ageSec * 15.0F);
                if (rArm != null) rArm.pitch -= 1.35F + swing * 0.75F;
                if (body != null) body.yaw += swing * 0.22F;
            }
            case "sneak", "sneaking" -> {
                if (body != null) { body.pitch += 0.38F; body.pivotY += 2.5F; }
            }
            default -> {
                if (rArm != null) rArm.roll += 0.08F + breath * 0.04F;
                if (lArm != null) lArm.roll -= 0.08F + breath * 0.04F;
                if (tail != null) tail.yaw += breath * 0.28F;
            }
        }
    }

    private static float[] sample(List<Keyframe> frames, float t, MolangEvaluator.Context ctx) {
        if (frames.size() == 1 || t <= frames.get(0).time) {
            Keyframe k = frames.get(0);
            return new float[]{k.x.eval(ctx), k.y.eval(ctx), k.z.eval(ctx)};
        }
        Keyframe last = frames.get(frames.size() - 1);
        if (t >= last.time) {
            return new float[]{last.x.eval(ctx), last.y.eval(ctx), last.z.eval(ctx)};
        }
        for (int i = 0; i < frames.size() - 1; i++) {
            Keyframe a = frames.get(i);
            Keyframe b = frames.get(i + 1);
            if (t >= a.time && t <= b.time) {
                float span = Math.max(0.0001F, b.time - a.time);
                float alpha = (t - a.time) / span;
                float ax = a.x.eval(ctx), ay = a.y.eval(ctx), az = a.z.eval(ctx);
                float bx = b.x.eval(ctx), by = b.y.eval(ctx), bz = b.z.eval(ctx);
                return new float[]{
                        ax + (bx - ax) * alpha,
                        ay + (by - ay) * alpha,
                        az + (bz - az) * alpha
                };
            }
        }
        return new float[]{last.x.eval(ctx), last.y.eval(ctx), last.z.eval(ctx)};
    }
}
