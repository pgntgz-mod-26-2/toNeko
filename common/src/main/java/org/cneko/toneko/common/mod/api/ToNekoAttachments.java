package org.cneko.toneko.common.mod.api;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;

import java.util.Optional;

import static org.cneko.toneko.common.mod.util.ResourceLocationUtil.toNekoLoc;

/** Synchronized player attachments replacing foreign-entity SynchedEntityData IDs. */
public final class ToNekoAttachments {
    private ToNekoAttachments() {}

    public static final AttachmentType<Optional<BlockPos>> RESTING_BED = AttachmentRegistry.create(
            toNekoLoc("resting_bed"),
            builder -> builder
                    .initializer(Optional::empty)
                    .syncWith(ByteBufCodecs.optional(BlockPos.STREAM_CODEC), AttachmentSyncPredicate.all())
    );

    public static void init() {
        // Eagerly registers attachment types during mod bootstrap before NeoForge RegisterEvent(ATTACHMENT_TYPES).
    }
}
