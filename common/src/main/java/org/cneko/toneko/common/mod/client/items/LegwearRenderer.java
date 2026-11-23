package org.cneko.toneko.common.mod.client.items;

import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.model.DefaultedItemGeoModel;
import com.geckolib.renderer.GeoArmorRenderer;
import com.geckolib.renderer.base.BoneSnapshots;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.cneko.toneko.common.mod.items.LegwearItem;
import org.cneko.toneko.common.mod.misc.WetnessUtil;

import java.util.List;

import static org.cneko.toneko.common.Bootstrap.MODID;

/**
 * 丝袜渲染器：按 D 值切换半透明管线实现透肉感，
 * 按袜口高度隐藏超出部分的骨骼段，左右腿独立染色。
 *
 * <h2>GeckoLib 5.5 渲染状态说明</h2>
 * 直接继承 {@link GeoArmorRenderer}（而非 {@code DyeableGeoArmorRenderer}），
 * 确保 {@code super.adjustModelBonesForRender} 正常将 {@code armorLeftLeg}/{@code armorRightLeg}
 * 绑定到玩家腿部骨骼变换。
 */
public class LegwearRenderer<S extends HumanoidRenderState & GeoRenderState> extends GeoArmorRenderer<LegwearItem<?>, S> {

    // 各段显隐阈值（对应 geo 模型：foot y-0.05~3.0 / calf y3.0~6.5 / thigh y6.5~12.0）
    private static final float SEGMENT_THRESHOLD_FOOT = 0.20f;
    private static final float SEGMENT_THRESHOLD_CALF = 0.50f;
    private static final float SEGMENT_THRESHOLD_THIGH = 0.80f;

    public LegwearRenderer() {
        super(new DefaultedItemGeoModel<>(Identifier.fromNamespaceAndPath(MODID, "legwear/legwear")));
    }

    @Override
    public int getRenderColor(LegwearItem<?> item, GeoArmorRenderer.RenderData data, float partialTick) {
        ItemStack stack = data.itemStack();
        if (stack.isEmpty()) return -1;
        int rgb = LegwearItem.getLeftRenderColor(stack);
        int alpha = renderAlpha(stack);
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    @Override
    public void captureDefaultRenderState(LegwearItem<?> item, GeoArmorRenderer.RenderData data,
                                          S state, float partialTick) {
        super.captureDefaultRenderState(item, data, state, partialTick);
        state.addGeckolibData(NekoArmorRenderer.ITEM_STACK, data.itemStack());
    }

    // === 按 denier 切 RenderType：40D+ 不透明，以下半透明透肉 ===

    @Override
    public RenderType getRenderType(S state, Identifier texture) {
        ItemStack stack = state.getOrDefaultGeckolibData(NekoArmorRenderer.ITEM_STACK, ItemStack.EMPTY);
        return pickRenderType(stack, texture);
    }

    /** 按 denier / 湿度选择渲染管线。 */
    private static RenderType pickRenderType(ItemStack stack, Identifier texture) {
        if (stack.isEmpty()) return RenderTypes.armorCutoutNoCull(texture);
        int denier = LegwearItem.getDenier(stack);
        int wetness = WetnessUtil.get(stack);
        // 40D+ 不透明，但湿透（>=50）时贴肉透出肤色，切回半透明管线
        if (denier >= 40 && wetness < 50) return RenderTypes.armorCutoutNoCull(texture);
        return RenderTypes.entityTranslucent(texture);
    }

    /** 按袜口高度隐藏段（每帧在骨骼编译阶段重设） */
    @Override
    public void adjustModelBonesForRender(RenderPassInfo<S> info, BoneSnapshots snapshots) {
        super.adjustModelBonesForRender(info, snapshots);
        ItemStack stack = info.renderState().getOrDefaultGeckolibData(NekoArmorRenderer.ITEM_STACK, ItemStack.EMPTY);
        if (stack.isEmpty()) return;
        float length = LegwearItem.getStockingTopHeight(stack);
        boolean foot = length >= SEGMENT_THRESHOLD_FOOT;
        boolean calf = length >= SEGMENT_THRESHOLD_CALF;
        boolean thigh = length >= SEGMENT_THRESHOLD_THIGH;

        for (String side : List.of("L", "R")) {
            setBoneSkipped(snapshots, "legwearFoot" + side, !foot);
            setBoneSkipped(snapshots, "legwearCalf" + side, !calf);
            setBoneSkipped(snapshots, "legwearThigh" + side, !thigh);
            setBoneSkipped(snapshots, "legwearCuffFoot" + side, !(foot && !calf));
            setBoneSkipped(snapshots, "legwearCuffCalf" + side, !(calf && !thigh));
        }
    }

    @Override
    public void submitRenderTasks(RenderPassInfo<S> info, OrderedSubmitNodeCollector collector, RenderType renderType) {
        if (renderType == null) return;
        ItemStack stack = info.renderState().getOrDefaultGeckolibData(NekoArmorRenderer.ITEM_STACK, ItemStack.EMPTY);
        if (stack.isEmpty()) {
            super.submitRenderTasks(info, collector, renderType);
            return;
        }
        int leftRgb = LegwearItem.getLeftRenderColor(stack);
        int rightRgb = LegwearItem.getRightRenderColor(stack);
        if (leftRgb == rightRgb) {
            super.submitRenderTasks(info, collector, renderType);
            return;
        }
        BakedGeoModel model = info.model();
        if (model.isMissingno()) {
            super.submitRenderTasks(info, collector, renderType);
            return;
        }
        int alpha = renderAlpha(stack);
        int leftColor = (alpha << 24) | (leftRgb & 0xFFFFFF);
        int rightColor = (alpha << 24) | (rightRgb & 0xFFFFFF);
        int light = info.packedLight();
        int overlay = info.packedOverlay();

        collector.submitCustomGeometry(info.poseStack(), renderType, (pose, buffer) -> {
            PoseStack poseStack = info.poseStack();
            poseStack.pushPose();
            poseStack.last().set(pose);
            info.renderPosed(() -> {
                model.getBone("armorLeftLeg").ifPresent(bone -> bone.positionAndRender(info, buffer, light, overlay, leftColor));
                model.getBone("armorRightLeg").ifPresent(bone -> bone.positionAndRender(info, buffer, light, overlay, rightColor));
            });
            poseStack.popPose();
        });
    }

    private static void setBoneSkipped(BoneSnapshots snapshots, String name, boolean skipped) {
        if (skipped) {
            snapshots.ifPresent(name, snapshot -> snapshot.skipRender(true));
        }
    }

    /** denier → alpha（0~255）：5D 极透、20D 透肉、40D 不透明 */
    private static int denierAlpha(int denier) {
        if (denier >= 40) return 255;
        if (denier >= 20) return 160;
        return 70;
    }

    /** 渲染 alpha：D 值透肉基础上，湿透进一步贴肉透出肤色（alpha 下调 = 更透） */
    private static int renderAlpha(ItemStack stack) {
        int alpha = denierAlpha(LegwearItem.getDenier(stack));
        int wetness = WetnessUtil.get(stack);
        if (wetness >= 80) alpha = (int) (alpha * 0.6f);
        else if (wetness >= 50) alpha = (int) (alpha * 0.8f);
        return Math.max(0, Math.min(255, alpha));
    }
}
