package com.mayank.aicompanion.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * V3.1.0 Full Native Bedrock / YSM 1.12.0+ Geometry & Direct Mesh Renderer.
 * Supports BOTH:
 * - Standard Box UV ("uv": [u, v])
 * - Exact Per-Face UV ("uv": {"north": {"uv": [u, v], "uv_size": [uw, vh], "uv_rotation": ...}, ...})
 *   including negative uv_size, zero-thickness hair/ribbon planes, cube-level rotations, and bone scales!
 */
public class BedrockGeometryParser {

    public static class Quad {
        public final float[] px = new float[4];
        public final float[] py = new float[4];
        public final float[] pz = new float[4];
        public final float[] u = new float[4];
        public final float[] v = new float[4];
        public final float nx, ny, nz;

        public Quad(float x0, float y0, float z0, float u0, float v0,
                    float x1, float y1, float z1, float u1, float v1,
                    float x2, float y2, float z2, float u2, float v2,
                    float x3, float y3, float z3, float u3, float v3,
                    float nx, float ny, float nz) {
            px[0] = x0; py[0] = y0; pz[0] = z0; u[0] = u0; v[0] = v0;
            px[1] = x1; py[1] = y1; pz[1] = z1; u[1] = u1; v[1] = v1;
            px[2] = x2; py[2] = y2; pz[2] = z2; u[2] = u2; v[2] = v2;
            px[3] = x3; py[3] = y3; pz[3] = z3; u[3] = u3; v[3] = v3;
            this.nx = nx; this.ny = ny; this.nz = nz;
        }
    }

    public static class MeshCube {
        public final float relPivotX, relPivotY, relPivotZ; // in block units (/16)
        public final float rotX, rotY, rotZ;                // radians
        public final boolean hasRotation;
        public final List<Quad> quads;

        public MeshCube(float rpx, float rpy, float rpz, float rx, float ry, float rz, List<Quad> quads) {
            this.relPivotX = rpx;
            this.relPivotY = rpy;
            this.relPivotZ = rpz;
            this.rotX = rx;
            this.rotY = ry;
            this.rotZ = rz;
            this.hasRotation = (Math.abs(rx) > 1e-4F || Math.abs(ry) > 1e-4F || Math.abs(rz) > 1e-4F);
            this.quads = quads;
        }
    }

    public static class BoneNode {
        public final String name;
        public final String lowerName;
        public final @Nullable String parentName;
        public final List<BoneNode> children = new ArrayList<>();
        public final List<MeshCube> cubes = new ArrayList<>();

        // Default rest transform in Java ModelPart space (pixels: +Y down, -Z front, -X right)
        public final float defPivotX, defPivotY, defPivotZ;
        public final float defPitch, defYaw, defRoll;

        // Current animated transform (reset every frame)
        public float pivotX, pivotY, pivotZ;
        public float pitch, yaw, roll;
        public float xScale = 1.0F, yScale = 1.0F, zScale = 1.0F;

        public BoneNode(String name, @Nullable String parentName,
                        float px, float py, float pz,
                        float pitch, float yaw, float roll) {
            this.name = name;
            this.lowerName = name.toLowerCase(Locale.ROOT);
            this.parentName = parentName;
            this.defPivotX = px;
            this.defPivotY = py;
            this.defPivotZ = pz;
            this.defPitch = pitch;
            this.defYaw = yaw;
            this.defRoll = roll;
            reset();
        }

        public void reset() {
            this.pivotX = defPivotX;
            this.pivotY = defPivotY;
            this.pivotZ = defPivotZ;
            this.pitch = defPitch;
            this.yaw = defYaw;
            this.roll = defRoll;
            this.xScale = 1.0F;
            this.yScale = 1.0F;
            this.zScale = 1.0F;
        }

        public void applyTransform(MatrixStack matrices) {
            matrices.translate(pivotX / 16.0F, pivotY / 16.0F, pivotZ / 16.0F);
            if (pitch != 0.0F || yaw != 0.0F || roll != 0.0F) {
                matrices.multiply(new Quaternionf().rotationZYX(roll, yaw, pitch));
            }
            if (xScale != 1.0F || yScale != 1.0F || zScale != 1.0F) {
                matrices.scale(xScale, yScale, zScale);
            }
        }

        public void render(MatrixStack matrices, VertexConsumer vc, int light, int overlay, int color) {
            if (Math.abs(xScale) < 1e-4F || Math.abs(yScale) < 1e-4F || Math.abs(zScale) < 1e-4F) {
                return; // Bone hidden by animation (e.g. scale = 0 for hidden YSM props!)
            }

            matrices.push();
            applyTransform(matrices);

            if (!cubes.isEmpty()) {
                for (MeshCube cube : cubes) {
                    if (cube.hasRotation) {
                        matrices.push();
                        matrices.translate(cube.relPivotX, cube.relPivotY, cube.relPivotZ);
                        matrices.multiply(new Quaternionf().rotationZYX(cube.rotZ, cube.rotY, cube.rotX));
                        emitQuads(matrices.peek(), vc, cube.quads, light, overlay, color);
                        matrices.pop();
                    } else {
                        emitQuads(matrices.peek(), vc, cube.quads, light, overlay, color);
                    }
                }
            }

            for (BoneNode child : children) {
                child.render(matrices, vc, light, overlay, color);
            }
            matrices.pop();
        }
    }

    private static void emitQuads(MatrixStack.Entry entry, VertexConsumer vc, List<Quad> quads,
                                  int light, int overlay, int color) {
        Matrix4f posMat = entry.getPositionMatrix();
        Matrix3f normMat = entry.getNormalMatrix();
        Vector4f pos = new Vector4f();
        Vector3f norm = new Vector3f();

        for (Quad q : quads) {
            norm.set(q.nx, q.ny, q.nz).mul(normMat);
            float nl = norm.length();
            if (nl > 1e-6F) norm.div(nl);

            for (int i = 0; i < 4; i++) {
                pos.set(q.px[i], q.py[i], q.pz[i], 1.0F).mul(posMat);
                vc.vertex(pos.x, pos.y, pos.z, color, q.u[i], q.v[i], overlay, light, norm.x, norm.y, norm.z);
            }
        }
    }

    public static class ParsedModel {
        public final List<BoneNode> rootBones;
        public final Map<String, BoneNode> bonesByName;
        public final Map<String, BoneNode> bonesByLowerName;
        public final List<BoneNode> rightHandChain;
        public final List<BoneNode> leftHandChain;
        public final float headPivotY;

        public ParsedModel(List<BoneNode> rootBones,
                           Map<String, BoneNode> bonesByName,
                           Map<String, BoneNode> bonesByLowerName,
                           List<BoneNode> rightHandChain,
                           List<BoneNode> leftHandChain,
                           float headPivotY) {
            this.rootBones = rootBones;
            this.bonesByName = bonesByName;
            this.bonesByLowerName = bonesByLowerName;
            this.rightHandChain = rightHandChain;
            this.leftHandChain = leftHandChain;
            this.headPivotY = headPivotY;
        }

        public void resetAllBones() {
            for (BoneNode bone : bonesByName.values()) {
                bone.reset();
            }
        }

        public void render(MatrixStack matrices, VertexConsumer vc, int light, int overlay) {
            for (BoneNode root : rootBones) {
                root.render(matrices, vc, light, overlay, 0xFFFFFFFF);
            }
        }

        @Nullable
        public BoneNode findBone(String... aliases) {
            for (String a : aliases) {
                BoneNode exact = bonesByName.get(a);
                if (exact != null) return exact;
                BoneNode low = bonesByLowerName.get(a.toLowerCase(Locale.ROOT));
                if (low != null) return low;
            }
            return null;
        }
    }

    private static class RawBone {
        String name;
        @Nullable String parent;
        float px, py, pz;
        float rx, ry, rz;
        boolean mirror;
        JsonArray cubes;
    }

    @Nullable
    public static ParsedModel parse(String jsonText) {
        try {
            JsonElement rootEl = JsonParser.parseString(jsonText);
            if (!rootEl.isJsonObject()) return null;
            JsonObject rootObj = rootEl.getAsJsonObject();

            int texW = 64;
            int texH = 64;
            JsonArray bonesArr = null;

            if (rootObj.has("minecraft:geometry") && rootObj.get("minecraft:geometry").isJsonArray()) {
                JsonArray geomArr = rootObj.getAsJsonArray("minecraft:geometry");
                if (geomArr.isEmpty()) return null;
                JsonObject geom = geomArr.get(0).getAsJsonObject();
                if (geom.has("description") && geom.get("description").isJsonObject()) {
                    JsonObject desc = geom.getAsJsonObject("description");
                    texW = Math.max(16, getInt(desc, "texture_width", 64));
                    texH = Math.max(16, getInt(desc, "texture_height", 64));
                }
                if (geom.has("bones") && geom.get("bones").isJsonArray()) {
                    bonesArr = geom.getAsJsonArray("bones");
                }
            } else {
                for (Map.Entry<String, JsonElement> e : rootObj.entrySet()) {
                    if (e.getKey().startsWith("geometry.") && e.getValue().isJsonObject()) {
                        JsonObject geom = e.getValue().getAsJsonObject();
                        texW = Math.max(16, getInt(geom, "texturewidth", getInt(geom, "texture_width", 64)));
                        texH = Math.max(16, getInt(geom, "textureheight", getInt(geom, "texture_height", 64)));
                        if (geom.has("bones") && geom.get("bones").isJsonArray()) {
                            bonesArr = geom.getAsJsonArray("bones");
                            break;
                        }
                    }
                }
            }

            if (bonesArr == null || bonesArr.isEmpty()) return null;

            Map<String, RawBone> rawMap = new LinkedHashMap<>();
            float headPivotY = 24.0F;

            for (JsonElement el : bonesArr) {
                if (!el.isJsonObject()) continue;
                JsonObject bo = el.getAsJsonObject();
                String name = bo.has("name") ? bo.get("name").getAsString() : null;
                if (name == null || name.isBlank()) continue;

                RawBone rb = new RawBone();
                rb.name = name;
                rb.parent = (bo.has("parent") && bo.get("parent").isJsonPrimitive()) ? bo.get("parent").getAsString() : null;
                float[] piv = readVec3(bo.get("pivot"), 0, 0, 0);
                rb.px = piv[0]; rb.py = piv[1]; rb.pz = piv[2];
                float[] rot = readVec3(bo.get("rotation"), 0, 0, 0);
                rb.rx = rot[0]; rb.ry = rot[1]; rb.rz = rot[2];
                rb.mirror = bo.has("mirror") && bo.get("mirror").getAsBoolean();
                rb.cubes = (bo.has("cubes") && bo.get("cubes").isJsonArray()) ? bo.getAsJsonArray("cubes") : null;
                rawMap.put(name, rb);

                if (name.equalsIgnoreCase("head")) {
                    headPivotY = rb.py;
                }
            }

            Map<String, BoneNode> byName = new LinkedHashMap<>();
            Map<String, BoneNode> byLower = new LinkedHashMap<>();
            List<BoneNode> roots = new ArrayList<>();

            // Pass 1: Create BoneNodes with relative pivots and mesh cubes
            for (RawBone rb : rawMap.values()) {
                boolean hasParent = rb.parent != null && rawMap.containsKey(rb.parent);
                float jPivotX, jPivotY, jPivotZ;
                if (hasParent) {
                    RawBone p = rawMap.get(rb.parent);
                    jPivotX = rb.px - p.px;
                    jPivotY = -(rb.py - p.py);
                    jPivotZ = rb.pz - p.pz;
                } else {
                    jPivotX = rb.px;
                    jPivotY = 24.0F - rb.py;
                    jPivotZ = rb.pz;
                }

                BoneNode node = new BoneNode(
                        rb.name,
                        hasParent ? rb.parent : null,
                        jPivotX, jPivotY, jPivotZ,
                        (float) Math.toRadians(rb.rx),
                        (float) Math.toRadians(rb.ry),
                        (float) Math.toRadians(rb.rz)
                );

                if (rb.cubes != null) {
                    for (JsonElement ce : rb.cubes) {
                        if (!ce.isJsonObject()) continue;
                        MeshCube mc = buildMeshCube(ce.getAsJsonObject(), rb.px, rb.py, rb.pz, rb.mirror, texW, texH);
                        if (mc != null && !mc.quads.isEmpty()) {
                            node.cubes.add(mc);
                        }
                    }
                }

                byName.put(rb.name, node);
                byLower.put(node.lowerName, node);
            }

            // Pass 2: Link parent -> children tree
            for (BoneNode node : byName.values()) {
                if (node.parentName != null && byName.containsKey(node.parentName)) {
                    byName.get(node.parentName).children.add(node);
                } else {
                    roots.add(node);
                }
            }

            List<BoneNode> rightHandChain = buildChain(findHandBone(byLower, true), byName);
            List<BoneNode> leftHandChain = buildChain(findHandBone(byLower, false), byName);

            return new ParsedModel(roots, byName, byLower, rightHandChain, leftHandChain, headPivotY);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static MeshCube buildMeshCube(JsonObject co, float bonePx, float bonePy, float bonePz,
                                          boolean boneMirror, int texW, int texH) {
        float[] origin = readVec3(co.get("origin"), 0, 0, 0);
        float[] size = readVec3(co.get("size"), 0, 0, 0);
        float inflate = (co.has("inflate") && co.get("inflate").isJsonPrimitive()) ? co.get("inflate").getAsFloat() : 0.0F;
        boolean mirror = (co.has("mirror") && co.get("mirror").isJsonPrimitive()) ? co.get("mirror").getAsBoolean() : boneMirror;

        float[] cRot = readVec3(co.get("rotation"), 0, 0, 0);
        boolean hasCubeRot = (Math.abs(cRot[0]) > 1e-3F || Math.abs(cRot[1]) > 1e-3F || Math.abs(cRot[2]) > 1e-3F);
        float[] cPiv = hasCubeRot ? readVec3(co.get("pivot"), bonePx, bonePy, bonePz) : new float[]{bonePx, bonePy, bonePz};

        float refPx = cPiv[0];
        float refPy = cPiv[1];
        float refPz = cPiv[2];

        // Cube bounds in Java ModelPart block units (/16)
        float x0 = (origin[0] - refPx - inflate) / 16.0F;
        float x1 = (origin[0] + size[0] - refPx + inflate) / 16.0F;
        float y0 = (refPy - origin[1] - size[1] - inflate) / 16.0F; // Top (-Y)
        float y1 = (refPy - origin[1] + inflate) / 16.0F;           // Bottom (+Y)
        float z0 = (origin[2] - refPz - inflate) / 16.0F;           // North (-Z, front)
        float z1 = (origin[2] + size[2] - refPz + inflate) / 16.0F; // South (+Z, back)

        List<Quad> quads = new ArrayList<>(6);
        JsonElement uvEl = co.get("uv");

        if (uvEl != null && uvEl.isJsonObject()) {
            // PER-FACE UV OBJECT (Used by YSM Default, Elf, MoMo, Alex, Steve, etc.)
            JsonObject uvObj = uvEl.getAsJsonObject();
            addPerFaceQuad(quads, uvObj, "north", x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, 0, 0, -1, texW, texH);
            addPerFaceQuad(quads, uvObj, "south", x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, 0, 0, 1, texW, texH);
            addPerFaceQuad(quads, uvObj, "east",  x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, -1, 0, 0, texW, texH);
            addPerFaceQuad(quads, uvObj, "west",  x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, 1, 0, 0, texW, texH);
            addPerFaceQuad(quads, uvObj, "up",    x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0, -1, 0, texW, texH);
            addPerFaceQuad(quads, uvObj, "down",  x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 1, 0, texW, texH);
        } else {
            // STANDARD BOX UV ([u, v])
            float u = 0, v = 0;
            if (uvEl != null && uvEl.isJsonArray() && uvEl.getAsJsonArray().size() >= 2) {
                u = uvEl.getAsJsonArray().get(0).getAsFloat();
                v = uvEl.getAsJsonArray().get(1).getAsFloat();
            }
            float w = (float) Math.floor(size[0]);
            float h = (float) Math.floor(size[1]);
            float d = (float) Math.floor(size[2]);

            float invW = 1.0F / texW;
            float invH = 1.0F / texH;

            // Compute standard Bedrock/Minecraft box UV rectangles
            float nU0 = (u + d) * invW,         nU1 = (u + d + w) * invW;
            float sU0 = (u + d + w + d) * invW, sU1 = (u + d + w + d + w) * invW;
            float eU0 = u * invW,               eU1 = (u + d) * invW;
            float wU0 = (u + d + w) * invW,     wU1 = (u + d + w + d) * invW;
            float sideV0 = (v + d) * invH,      sideV1 = (v + d + h) * invH;

            float upU0 = (u + d) * invW,        upU1 = (u + d + w) * invW;
            float dnU0 = (u + d + w) * invW,    dnU1 = (u + d + w + w) * invW;
            float capV0 = v * invH,             capV1 = (v + d) * invH;

            if (mirror) {
                float t;
                t = nU0; nU0 = nU1; nU1 = t;
                t = sU0; sU0 = sU1; sU1 = t;
                float te0 = eU0, te1 = eU1;
                eU0 = wU1; eU1 = wU0;
                wU0 = te1; wU1 = te0;
                t = upU0; upU0 = upU1; upU1 = t;
                t = dnU0; dnU0 = dnU1; dnU1 = t;
            }

            if (w > 0 || h > 0) {
                quads.add(new Quad(x0, y0, z0, nU0, sideV0, x1, y0, z0, nU1, sideV0, x1, y1, z0, nU1, sideV1, x0, y1, z0, nU0, sideV1, 0, 0, -1));
                quads.add(new Quad(x1, y0, z1, sU0, sideV0, x0, y0, z1, sU1, sideV0, x0, y1, z1, sU1, sideV1, x1, y1, z1, sU0, sideV1, 0, 0, 1));
            }
            if (d > 0 || h > 0) {
                quads.add(new Quad(x0, y0, z1, eU0, sideV0, x0, y0, z0, eU1, sideV0, x0, y1, z0, eU1, sideV1, x0, y1, z1, eU0, sideV1, -1, 0, 0));
                quads.add(new Quad(x1, y0, z0, wU0, sideV0, x1, y0, z1, wU1, sideV0, x1, y1, z1, wU1, sideV1, x1, y1, z0, wU0, sideV1, 1, 0, 0));
            }
            if (w > 0 || d > 0) {
                quads.add(new Quad(x0, y0, z1, upU0, capV0, x1, y0, z1, upU1, capV0, x1, y0, z0, upU1, capV1, x0, y0, z0, upU0, capV1, 0, -1, 0));
                quads.add(new Quad(x0, y1, z0, dnU0, capV1, x1, y1, z0, dnU1, capV1, x1, y1, z1, dnU1, capV0, x0, y1, z1, dnU0, capV0, 0, 1, 0));
            }
        }

        float relPx = (refPx - bonePx) / 16.0F;
        float relPy = -(refPy - bonePy) / 16.0F;
        float relPz = (refPz - bonePz) / 16.0F;

        return new MeshCube(
                relPx, relPy, relPz,
                (float) Math.toRadians(cRot[0]),
                (float) Math.toRadians(cRot[1]),
                (float) Math.toRadians(cRot[2]),
                quads
        );
    }

    private static void addPerFaceQuad(List<Quad> quads, JsonObject uvObj, String faceKey,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       float x3, float y3, float z3,
                                       float nx, float ny, float nz,
                                       int texW, int texH) {
        if (!uvObj.has(faceKey) || !uvObj.get(faceKey).isJsonObject()) return;
        JsonObject f = uvObj.getAsJsonObject(faceKey);
        if (!f.has("uv") || !f.get("uv").isJsonArray()) return;
        JsonArray uv = f.getAsJsonArray("uv");
        if (uv.size() < 2) return;

        float uStart = uv.get(0).getAsFloat();
        float vStart = uv.get(1).getAsFloat();
        float uSize = 0.0F;
        float vSize = 0.0F;
        if (f.has("uv_size") && f.get("uv_size").isJsonArray()) {
            JsonArray sz = f.getAsJsonArray("uv_size");
            if (sz.size() >= 2) {
                uSize = sz.get(0).getAsFloat();
                vSize = sz.get(1).getAsFloat();
            }
        }
        if (Math.abs(uSize) < 1e-4F && Math.abs(vSize) < 1e-4F) {
            return; // Invisible face (uv_size [0, 0])
        }

        float u0 = uStart / texW;
        float v0 = vStart / texH;
        float u1 = (uStart + uSize) / texW;
        float v1 = (vStart + vSize) / texH;

        float[] cu = {u0, u1, u1, u0};
        float[] cv = {v0, v0, v1, v1};

        int rot = (f.has("uv_rotation") && f.get("uv_rotation").isJsonPrimitive()) ? f.get("uv_rotation").getAsInt() : 0;
        int steps = ((rot / 90) % 4 + 4) % 4;
        if (steps != 0) {
            float[] ru = new float[4];
            float[] rv = new float[4];
            for (int i = 0; i < 4; i++) {
                int src = (i + 4 - steps) % 4;
                ru[i] = cu[src];
                rv[i] = cv[src];
            }
            cu = ru;
            cv = rv;
        }

        quads.add(new Quad(
                x0, y0, z0, cu[0], cv[0],
                x1, y1, z1, cu[1], cv[1],
                x2, y2, z2, cu[2], cv[2],
                x3, y3, z3, cu[3], cv[3],
                nx, ny, nz
        ));
    }

    @Nullable
    private static BoneNode findHandBone(Map<String, BoneNode> byLower, boolean right) {
        String[] candidates = right
                ? new String[]{"righthandlocator", "righthand", "rightitem", "rightarm", "right_arm", "armright"}
                : new String[]{"lefthandlocator", "lefthand", "leftitem", "leftarm", "left_arm", "armleft"};
        for (String c : candidates) {
            if (byLower.containsKey(c)) return byLower.get(c);
        }
        return null;
    }

    private static List<BoneNode> buildChain(@Nullable BoneNode leaf, Map<String, BoneNode> byName) {
        List<BoneNode> chain = new ArrayList<>();
        BoneNode cur = leaf;
        int guard = 24;
        while (cur != null && guard-- > 0) {
            chain.add(0, cur);
            cur = cur.parentName != null ? byName.get(cur.parentName) : null;
        }
        return chain;
    }

    private static int getInt(JsonObject obj, String key, int def) {
        return (obj.has(key) && obj.get(key).isJsonPrimitive()) ? obj.get(key).getAsInt() : def;
    }

    private static float[] readVec3(@Nullable JsonElement el, float dx, float dy, float dz) {
        if (el != null && el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            if (arr.size() >= 3) {
                return new float[]{
                        arr.get(0).getAsFloat(),
                        arr.get(1).getAsFloat(),
                        arr.get(2).getAsFloat()
                };
            }
        }
        return new float[]{dx, dy, dz};
    }
}
