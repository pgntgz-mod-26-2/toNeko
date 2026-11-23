package org.cneko.toneko.common.mod.mixin;

import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/**
 * 在模组初始化阶段读取炼药锅分发表已注册的物品交互，避免提前构造触发组件未绑定异常的 {@code ItemStack}。
 */
@Mixin(CauldronInteraction.Dispatcher.class)
public interface CauldronDispatcherAccessor {
    @Accessor("items")
    Map<Item, CauldronInteraction> toneko$getItems();
}
