package com.mayank.aicompanion.client.render;

import com.mayank.aicompanion.client.model.BedrockAnimationParser;
import com.mayank.aicompanion.client.model.BedrockGeometryParser;
import com.mayank.aicompanion.client.model.MolangEvaluator;
import com.mayank.aicompanion.client.model.NpcModelRegistry;
import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.util.List;

/**
 * V3.1.0 Independent Real YSM 3D Model & Animation Renderer (Zero Player Mirroring!).
 * Renders all 27 real YSM models + real YSM animations (idle, walk, run, jump, sneak, swing_hand, sleep,
 * ear twitches, eye blinking, eye tracking) AND custom/built-in models with clean stop-on-finish swing!
 */
public class CompanionEntityRenderer extends EntityRenderer<CompanionEntity> {
    private static final Identifier FALLBACK_TEXTURE = Identifier.ofVanilla("textures/entity/player/wide/steve.png");
    private final HeldItemRenderer heldItemRenderer;

    public CompanionEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.heldItemRenderer = ctx.getHeldItemRenderer();
        this.shadowRadius = 0.45F;
    }

    @Override
    public void render(CompanionEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        NpcModelRegistry.PreviewState preview = NpcModelRegistry.getPreview(entity.getUuid());
        String modelId = preview != null ? preview.modelId : entity.getCustomModelId();
        String texId = preview != null ? preview.textureId : entity.getCustomTextureId();
        String forcedAnim = preview != null ? preview.previewAnim : "auto";

        NpcModelRegistry.LoadedNpcModel loaded = NpcModelRegistry.getModel(modelId);
        if (loaded == null) return;

        BedrockGeometryParser.ParsedModel model = loaded.geometry;
        Identifier texture = loaded.resolveTexture(texId);

        model.resetAllBones();

        float ageSec = (entity.age + tickDelta) / 20.0F;
        float limbSpeed = entity.limbAnimator.getSpeed(tickDelta);
        float limbPos = entity.limbAnimator.getPos(tickDelta);
        boolean sleeping = entity.isSleeping() && preview == null;

        float bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, entity.prevBodyYaw, entity.bodyYaw);
        float headYaw = MathHelper.lerpAngleDegrees(tickDelta, entity.prevHeadYaw, entity.headYaw);
        float netHeadYaw = MathHelper.clamp(MathHelper.wrapDegrees(headYaw - bodyYaw), -70.0F, 70.0F);
        float headPitch = MathHelper.clamp(MathHelper.lerp(tickDelta, entity.prevPitch, entity.getPitch()), -45.0F, 45.0F);

        // Populate Molang evaluation context with NPC's OWN independent movement & state!
        MolangEvaluator.Context mCtx = new MolangEvaluator.Context();
        mCtx.lifeTime = ageSec;
        mCtx.animTime = ageSec;
        mCtx.groundSpeed = limbSpeed * 5.0F;
        mCtx.verticalSpeed = (float) entity.getVelocity().y * 20.0F;
        mCtx.headYaw = (sleeping || preview != null) ? 0.0F : netHeadYaw;
        mCtx.headPitch = (sleeping || preview != null) ? 0.0F : headPitch;
        mCtx.hasMainHand = !entity.getMainHandStack().isEmpty();
        mCtx.hasOffHand = !entity.getOffHandStack().isEmpty();
        mCtx.onGround = entity.isOnGround();
        mCtx.isSneaking = entity.isSneaking();
        mCtx.isSprinting = entity.isSprinting();
        mCtx.isInWater = entity.isTouchingWater();

        // 1. Apply YSM parallel background tracks (hides extra props like FOX/Mask/End_rod, animates ear twitches & eye blinks!)
        if (loaded.isYsmNative) {
            BedrockAnimationParser.applyYsmParallels(model, loaded.animations, ageSec, mCtx);
        }

        // 2. Determine & apply primary locomotion/action animation
        String activeAnim = determineAnimationState(entity, limbSpeed, forcedAnim, sleeping);
        BedrockAnimationParser.AnimationClip clip = resolveClip(loaded.animations, activeAnim);
        if (clip != null) {
            BedrockAnimationParser.applyClip(model, clip, ageSec, 1.0F, mCtx);
        } else {
            BedrockAnimationParser.applyProceduralFallback(model, activeAnim, ageSec, limbPos, limbSpeed);
        }

        // 3. Layer upper-body swing (Mining / Attacking) cleanly over walk/idle!
        boolean isSwinging = (preview == null && !sleeping && (entity.handSwinging || entity.isMiningNow()))
                || "swing_hand".equals(forcedAnim);
        if (isSwinging && !activeAnim.equals("swing_hand") && !activeAnim.equals("mine") && !activeAnim.equals("attack")) {
            BedrockAnimationParser.AnimationClip swingClip = loaded.animations.findClip(
                    entity.isMiningNow() ? "mine" : "swing_hand",
                    "swing_hand",
                    "attack"
            );
            if (swingClip != null) {
                float swingTime = entity.handSwinging
                        ? (entity.getHandSwingProgress(tickDelta) * swingClip.length)
                        : ageSec;
                BedrockAnimationParser.applyClip(model, swingClip, swingTime, 1.0F, mCtx);
            } else {
                float swing = entity.handSwinging ? entity.getHandSwingProgress(tickDelta) : ((ageSec * 2.5F) % 1.0F);
                BedrockGeometryParser.BoneNode rArm = model.findBone("RightArm", "right_arm", "ArmRight");
                if (rArm != null) {
                    rArm.pitch -= MathHelper.sin(swing * (float) Math.PI) * 1.35F;
                }
            }
        }

        // 4. Layer Eating or Shield Blocking
        if (!sleeping && preview == null) {
            if (entity.isEatingNow()) {
                BedrockAnimationParser.AnimationClip eatClip = loaded.animations.findClip("eat", "use_mainhand");
                if (eatClip != null) BedrockAnimationParser.applyClip(model, eatClip, ageSec, 1.0F, mCtx);
            } else if (entity.isShieldBlocking()) {
                BedrockAnimationParser.AnimationClip shieldClip = loaded.animations.findClip("shield", "use_offhand");
                if (shieldClip != null) BedrockAnimationParser.applyClip(model, shieldClip, ageSec, 1.0F, mCtx);
            }
        }

        // 5. Independent Head Look (NPC looks at its own target/owner, NEVER copies player camera!)
        if (!sleeping && preview == null) {
            BedrockGeometryParser.BoneNode head = model.findBone("Head", "MHead", "head");
            if (head != null) {
                head.yaw += (float) Math.toRadians(netHeadYaw);
                head.pitch += (float) Math.toRadians(headPitch);
            }
        }

        matrices.push();

        if (sleeping) {
            Direction sleepDir = entity.getSleepingDirection();
            float sleepYaw = sleepDir != null ? getSleepYaw(sleepDir) : bodyYaw;
            matrices.translate(0.0F, 0.18F, 0.0F);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sleepYaw));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(90.0F));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(270.0F));
        } else {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - bodyYaw));
        }

        // Scale cleanly using model's exact YSM height_scale * per-NPC size (1.0 to 3.0 blocks!)
        float sizeFactor;
        if (preview != null) {
            // In GUI preview, show visible size growth/shrink smoothly while fitting inside the preview box
            float norm = (entity.getNpcHeightBlocks() - CompanionEntity.MIN_NPC_HEIGHT)
                    / (CompanionEntity.MAX_NPC_HEIGHT - CompanionEntity.MIN_NPC_HEIGHT);
            sizeFactor = 0.68F + norm * 0.56F;
        } else {
            sizeFactor = entity.getNpcScaleFactor();
            this.shadowRadius = 0.45F * sizeFactor;
        }
        float s = loaded.renderScale * sizeFactor;
        matrices.scale(-s, -s, s);
        matrices.translate(0.0F, -1.501F, 0.0F);

        int overlay = OverlayTexture.packUv(
                OverlayTexture.getU(0.0F),
                OverlayTexture.getV(entity.hurtTime > 0 || entity.deathTime > 0)
        );

        VertexConsumer vc = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(texture));
        model.render(matrices, vc, light, overlay);

        if (!sleeping) {
            renderHeldItems(entity, model, matrices, vertexConsumers, light);
        }

        matrices.pop();

        if (preview == null && this.hasLabel(entity)) {
            this.renderLabelIfPresent(entity, entity.getDisplayName(), matrices, vertexConsumers, light, tickDelta);
        }
    }

    @org.jetbrains.annotations.Nullable
    private BedrockAnimationParser.AnimationClip resolveClip(BedrockAnimationParser.AnimationSet anims, String state) {
        return switch (state) {
            case "mine" -> anims.findClip("mine", "swing_hand", "attack", "idle");
            case "attack" -> anims.findClip("attack", "swing_hand", "idle");
            case "swing_hand" -> anims.findClip("swing_hand", "attack", "mine", "idle");
            case "sneak" -> anims.findClip("sneaking", "sneak", "idle");
            case "sleep" -> anims.findClip("sleep", "idle");
            case "jump" -> anims.findClip("jump", "idle");
            case "run" -> anims.findClip("run", "walk", "idle");
            case "walk" -> anims.findClip("walk", "idle");
            default -> anims.findClip("idle");
        };
    }

    private String determineAnimationState(CompanionEntity entity, float limbSpeed, String forcedAnim, boolean sleeping) {
        if (forcedAnim != null && !forcedAnim.equals("auto")) {
            return forcedAnim;
        }
        if (sleeping) return "sleep";
        if (!entity.isOnGround() && !entity.isTouchingWater() && entity.getVelocity().y > -0.8) {
            return "jump";
        }
        if (entity.isSneaking()) return "sneak";
        if (limbSpeed > 0.08F) {
            return (entity.isSprinting() || limbSpeed > 0.62F) ? "run" : "walk";
        }
        if (entity.isMiningNow()) return "mine";
        if (entity.handSwinging) return "attack";
        return "idle";
    }

    private void renderHeldItems(CompanionEntity entity, BedrockGeometryParser.ParsedModel model,
                                 MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {
        ItemStack mainHand = entity.getMainHandStack();
        if (!mainHand.isEmpty() && !model.rightHandChain.isEmpty()) {
            matrices.push();
            boolean isLocator = applyBoneChain(model.rightHandChain, matrices);
            if (!isLocator) {
                matrices.translate(-0.0625F, 0.5625F, 0.0625F);
            }
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0F));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F));
            heldItemRenderer.renderItem(entity, mainHand, ModelTransformationMode.THIRD_PERSON_RIGHT_HAND,
                    false, matrices, vertexConsumers, light);
            matrices.pop();
        }

        ItemStack offHand = entity.getOffHandStack();
        if (!offHand.isEmpty() && !model.leftHandChain.isEmpty()) {
            matrices.push();
            boolean isLocator = applyBoneChain(model.leftHandChain, matrices);
            if (!isLocator) {
                matrices.translate(0.0625F, 0.5625F, 0.0625F);
            }
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0F));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F));
            heldItemRenderer.renderItem(entity, offHand, ModelTransformationMode.THIRD_PERSON_LEFT_HAND,
                    true, matrices, vertexConsumers, light);
            matrices.pop();
        }
    }

    private boolean applyBoneChain(List<BedrockGeometryParser.BoneNode> chain, MatrixStack matrices) {
        boolean isLocator = false;
        for (BedrockGeometryParser.BoneNode bone : chain) {
            bone.applyTransform(matrices);
            if (bone.lowerName.contains("locator") || bone.lowerName.endsWith("hand")) {
                isLocator = true;
            }
        }
        return isLocator;
    }

    private static float getSleepYaw(Direction dir) {
        return switch (dir) {
            case SOUTH -> 90.0F;
            case WEST -> 0.0F;
            case NORTH -> 270.0F;
            case EAST -> 180.0F;
            default -> 0.0F;
        };
    }

    @Override
    public Identifier getTexture(CompanionEntity entity) {
        NpcModelRegistry.LoadedNpcModel m = NpcModelRegistry.getModel(entity.getCustomModelId());
        return m != null ? m.resolveTexture(entity.getCustomTextureId()) : FALLBACK_TEXTURE;
    }
}
