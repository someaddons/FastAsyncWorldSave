package com.fastasyncworldsave.mixin;

import com.fastasyncworldsave.FastAsyncWorldSave;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

import static com.fastasyncworldsave.FastAsyncWorldSave.LOGGER;

@Mixin(PlayerDataStorage.class)
public class PlayerDatStorageMixin
{
    @Redirect(method = "save", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/NbtIo;writeCompressed(Lnet/minecraft/nbt/CompoundTag;Ljava/io/File;)V"))
    private void writeAsync(final CompoundTag compoundTag, final File path, final Player player)
    {
        FastAsyncWorldSave.threadPool.submit(() -> {
            try
            {
                NbtIo.writeCompressed(compoundTag, path);
            }
            catch (IOException e)
            {
                LOGGER.warn("Failed to save player data for {}", player.getName().getString());
            }
        });
    }

    @Redirect(method = "save", at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;safeReplaceFile(Ljava/io/File;Ljava/io/File;Ljava/io/File;)V"))
    private void writeAsync(final File path3, final File path2, final File path4, final Player player)
    {
        FastAsyncWorldSave.threadPool.submit(() -> {
            try
            {
                Util.safeReplaceFile(path3, path2, path4);
            }
            catch (Exception e)
            {
                LOGGER.warn("Failed to save player data for {}", player.getName().getString());
            }
        });
    }
}
