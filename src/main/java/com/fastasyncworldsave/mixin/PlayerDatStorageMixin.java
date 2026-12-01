package com.fastasyncworldsave.mixin;

import com.fastasyncworldsave.FastAsyncWorldSave;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import static com.fastasyncworldsave.FastAsyncWorldSave.LOGGER;

@Mixin(PlayerDataStorage.class)
public class PlayerDatStorageMixin
{
    @Shadow
    @Final
    private File playerDir;

    @Unique
    private final Map<UUID, CompletableFuture<Void>> pending = new ConcurrentHashMap<>();

    @Inject(method = "load(Lnet/minecraft/server/players/NameAndId;Ljava/lang/String;)Ljava/util/Optional;", at = @At("HEAD"))
    private void awaitPendingSave(final NameAndId nameAndId, final String suffix, final CallbackInfoReturnable<Optional<CompoundTag>> cir)
    {
        final CompletableFuture<Void> pending = this.pending.get(nameAndId.id());
        if (pending != null)
        {
            try
            {
                pending.join();
            }
            catch (final Exception ignored)
            {

            }
        }
    }

    @Redirect(method = "save", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/NbtIo;writeCompressed(Lnet/minecraft/nbt/CompoundTag;Ljava/nio/file/Path;)V"))
    private void writeAsync(final CompoundTag tag, final Path tmp, final Player player)
    {
        final UUID id = player.getUUID();
        final String uuid = player.getStringUUID();
        final String name = player.getName().getString();
        final Runnable task = () -> writeFile(tag, tmp, uuid, name);

        final CompletableFuture<Void> next = pending.compute(id, (k, prev) -> {
            if (prev == null)
            {
                return CompletableFuture.runAsync(task, FastAsyncWorldSave.threadPool);
            }
            return prev.exceptionally(t -> null).thenRunAsync(task, FastAsyncWorldSave.threadPool);
        });

        next.whenComplete((r, t) -> pending.remove(id, next));
    }

    @Redirect(method = "save", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Util;safeReplaceFile(Ljava/nio/file/Path;Ljava/nio/file/Path;Ljava/nio/file/Path;)V"))
    private void skipSyncSwap(final Path dat, final Path tmp, final Path old) {}

    @Unique
    private void writeFile(final CompoundTag tag, final Path tmp, final String uuid, final String name)
    {
        try
        {
            NbtIo.writeCompressed(tag, tmp);
            Util.safeReplaceFile(new File(playerDir, uuid + ".dat").toPath(), tmp, new File(playerDir, uuid + ".dat_old").toPath());
        }
        catch (final Exception e)
        {
            LOGGER.warn("Failed to save player data for {}", name, e);
            tmp.toFile().delete();
        }
    }
}
