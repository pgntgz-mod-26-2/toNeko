package org.cneko.toneko.neoforge.client.items;

import com.geckolib.animatable.GeoItem;
import com.geckolib.animatable.client.GeoRenderProvider;
import com.geckolib.renderer.GeoArmorRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

import static org.cneko.toneko.common.Bootstrap.LOGGER;
import static org.cneko.toneko.neoforge.items.ToNekoItems.LEGWEAR_OVER_KNEE_HOLDER;
import static org.cneko.toneko.neoforge.items.ToNekoItems.LEGWEAR_PANTYHOSE_20D_HOLDER;
import static org.cneko.toneko.neoforge.items.ToNekoItems.LEGWEAR_PANTYHOSE_40D_HOLDER;
import static org.cneko.toneko.neoforge.items.ToNekoItems.LEGWEAR_PANTYHOSE_5D_HOLDER;
import static org.cneko.toneko.neoforge.items.ToNekoItems.NEKO_EARS_HOLDER;
import static org.cneko.toneko.neoforge.items.ToNekoItems.NEKO_PAWS_HOLDER;
import static org.cneko.toneko.neoforge.items.ToNekoItems.NEKO_TAIL_HOLDER;

/**
 * Curios 饰品客户端渲染（NeoForge 26.2）。
 * <p>
 * 将 Curios 槽位上的猫娘护甲 / 丝袜委托给物品自身的 GeckoLib {@link GeoArmorRenderer} 渲染。
 */
public final class NekoArmorCuriosRenderer {
    private static final ICurioRenderer GEO_ARMOR_CURIO_RENDERER = new GeoArmorCurioRenderer();

    private NekoArmorCuriosRenderer() {}

    /** 在 FMLClientSetupEvent#enqueueWork 中调用 */
    public static void init() {
        LOGGER.info("Registering NekoArmor & Legwear Curios renderers (GeoArmorRenderer adapter)");
        CuriosRendererRegistry.register(NEKO_EARS_HOLDER.get(), () -> GEO_ARMOR_CURIO_RENDERER);
        CuriosRendererRegistry.register(NEKO_TAIL_HOLDER.get(), () -> GEO_ARMOR_CURIO_RENDERER);
        CuriosRendererRegistry.register(NEKO_PAWS_HOLDER.get(), () -> GEO_ARMOR_CURIO_RENDERER);
        CuriosRendererRegistry.register(LEGWEAR_PANTYHOSE_40D_HOLDER.get(), () -> GEO_ARMOR_CURIO_RENDERER);
        CuriosRendererRegistry.register(LEGWEAR_PANTYHOSE_20D_HOLDER.get(), () -> GEO_ARMOR_CURIO_RENDERER);
        CuriosRendererRegistry.register(LEGWEAR_PANTYHOSE_5D_HOLDER.get(), () -> GEO_ARMOR_CURIO_RENDERER);
        CuriosRendererRegistry.register(LEGWEAR_OVER_KNEE_HOLDER.get(), () -> GEO_ARMOR_CURIO_RENDERER);
    }

    private static final class GeoArmorCurioRenderer implements ICurioRenderer {
        @Override
        public <S extends LivingEntityRenderState, M extends EntityModel<? super S>> void render(
                ItemStack stack,
                SlotContext slotContext,
                PoseStack poseStack,
                SubmitNodeCollector collector,
                int light,
                S renderState,
                RenderLayerParent<S, M> renderLayerParent,
                EntityRendererProvider.Context ctx,
                float limbSwing,
                float limbSwingAmount
        ) {
            if (stack.isEmpty() || !(stack.getItem() instanceof GeoItem)) return;
            if (!(renderState instanceof HumanoidRenderState humanoidState)) return;
            if (!(renderLayerParent.getModel() instanceof HumanoidModel<?> baseModel)) return;

            EquipmentSlot slot = resolveSlot(stack, slotContext.identifier());
            GeoArmorRenderer<?, ?> renderer = GeoRenderProvider.of(stack).getGeoArmorRenderer(stack, slot);
            if (renderer == null) return;

            renderPiece(renderer, stack, slot, slotContext.entity(), baseModel, humanoidState, poseStack, collector, light);
        }
    }

    private static EquipmentSlot resolveSlot(ItemStack stack, String slotIdentifier) {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable != null) {
            return equippable.slot();
        }
        return switch (slotIdentifier) {
            case "ears" -> EquipmentSlot.HEAD;
            case "tail" -> EquipmentSlot.CHEST;
            case "socks" -> EquipmentSlot.LEGS;
            default -> EquipmentSlot.FEET;
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T extends Item & GeoItem, R extends HumanoidRenderState & GeoRenderState> void renderPiece(
            GeoArmorRenderer rawRenderer,
            ItemStack stack,
            EquipmentSlot slot,
            LivingEntity wearer,
            HumanoidModel<?> baseModel,
            HumanoidRenderState sourceState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int light
    ) {
        GeoArmorRenderer<T, R> renderer = (GeoArmorRenderer<T, R>) rawRenderer;
        T item = (T) stack.getItem();
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        GeoArmorRenderer.RenderData data = new GeoArmorRenderer.RenderData(stack, slot, wearer, baseModel);

        // 为每件饰品独立分配状态，避免延迟合批提交时同帧多件 Curios 互相覆盖 DataTicket。
        // 当穿戴者为玩家（AvatarRenderState / PlayerModel）时，必须使用 AvatarRenderState，
        // 否则 GeoArmorRenderer.adjustModelBonesForRender 调用 baseModel.setupAnim 时会触发 ClassCastException。
        R pieceState = (sourceState instanceof AvatarRenderState)
                ? (R) (HumanoidRenderState) new AvatarRenderState()
                : renderer.createRenderState(item, data);
        copyHumanoidRenderState(sourceState, pieceState, light);
        if (sourceState instanceof AvatarRenderState srcAvatar && pieceState instanceof AvatarRenderState dstAvatar) {
            copyAvatarRenderState(srcAvatar, dstAvatar);
        }
        renderer.fillRenderState(item, data, pieceState, partialTick);

        CameraRenderState cameraState = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        renderer.performRenderPass(pieceState, poseStack, collector, cameraState, null);
    }

    private static void copyHumanoidRenderState(HumanoidRenderState src, HumanoidRenderState dst, int light) {
        dst.entityType = src.entityType;
        dst.x = src.x;
        dst.y = src.y;
        dst.z = src.z;
        dst.ageInTicks = src.ageInTicks;
        dst.isInvisible = src.isInvisible;
        dst.isInvisibleToPlayer = src.isInvisibleToPlayer;
        dst.lightCoords = light;
        dst.outlineColor = src.outlineColor;
        dst.bodyRot = src.bodyRot;
        dst.yRot = src.yRot;
        dst.xRot = src.xRot;
        dst.walkAnimationPos = src.walkAnimationPos;
        dst.walkAnimationSpeed = src.walkAnimationSpeed;
        dst.scale = src.scale;
        dst.ageScale = src.ageScale;
        dst.isBaby = src.isBaby;
        dst.isInWater = src.isInWater;
        dst.isAutoSpinAttack = src.isAutoSpinAttack;
        dst.hasRedOverlay = src.hasRedOverlay;
        dst.isUpsideDown = src.isUpsideDown;
        dst.pose = src.pose;
        dst.bedOrientation = src.bedOrientation;
        dst.mainArm = src.mainArm;
        dst.attackArm = src.attackArm;
        dst.rightArmPose = src.rightArmPose;
        dst.leftArmPose = src.leftArmPose;
        dst.swingAnimationType = src.swingAnimationType;
        dst.attackTime = src.attackTime;
        dst.swimAmount = src.swimAmount;
        dst.speedValue = src.speedValue;
        dst.maxCrossbowChargeDuration = src.maxCrossbowChargeDuration;
        dst.ticksUsingItem = src.ticksUsingItem;
        dst.useItemHand = src.useItemHand;
        dst.isCrouching = src.isCrouching;
        dst.isFallFlying = src.isFallFlying;
        dst.isVisuallySwimming = src.isVisuallySwimming;
        dst.isPassenger = src.isPassenger;
        dst.isUsingItem = src.isUsingItem;
        dst.elytraRotX = src.elytraRotX;
        dst.elytraRotY = src.elytraRotY;
        dst.elytraRotZ = src.elytraRotZ;
    }

    private static void copyAvatarRenderState(AvatarRenderState src, AvatarRenderState dst) {
        dst.skin = src.skin;
        dst.capeFlap = src.capeFlap;
        dst.capeLean = src.capeLean;
        dst.capeLean2 = src.capeLean2;
        dst.arrowCount = src.arrowCount;
        dst.stingerCount = src.stingerCount;
        dst.isSpectator = src.isSpectator;
        dst.showHat = src.showHat;
        dst.showJacket = src.showJacket;
        dst.showLeftPants = src.showLeftPants;
        dst.showRightPants = src.showRightPants;
        dst.showLeftSleeve = src.showLeftSleeve;
        dst.showRightSleeve = src.showRightSleeve;
        dst.showCape = src.showCape;
        dst.fallFlyingTimeInTicks = src.fallFlyingTimeInTicks;
        dst.shouldApplyFlyingYRot = src.shouldApplyFlyingYRot;
        dst.flyingYRot = src.flyingYRot;
        dst.parrotOnLeftShoulder = src.parrotOnLeftShoulder;
        dst.parrotOnRightShoulder = src.parrotOnRightShoulder;
        dst.id = src.id;
        dst.showExtraEars = src.showExtraEars;
    }
}
