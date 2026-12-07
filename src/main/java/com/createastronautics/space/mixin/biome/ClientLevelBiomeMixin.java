package com.createastronautics.space.mixin.biome;

import com.createastronautics.CreateAstronautics;
import com.createastronautics.ModDimensions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Where the client hasn't got a chunk yet, vanilla takes its biome to be plains - and the sky and fog colours
// are blended from the biomes around you, so walking up to the edge of what's loaded on Mars turned the sky
// Overworld blue (shader packs that go by the vanilla sky and fog colours too). Each of these worlds is one
// biome all over, so an unloaded chunk there is that biome.
@Mixin(ClientLevel.class)
public abstract class ClientLevelBiomeMixin {
    @Inject(method = "getUncachedNoiseBiome", at = @At("HEAD"), cancellable = true)
    private void createastronautics$ownBiome(int x, int y, int z, CallbackInfoReturnable<Holder<Biome>> cir) {
        ClientLevel level = (ClientLevel) (Object) this;
        ResourceKey<Biome> biome = createastronautics$biomeOf(level);
        if (biome != null) {
            level.registryAccess().registryOrThrow(Registries.BIOME).getHolder(biome).ifPresent(cir::setReturnValue);
        }
    }

    private static ResourceKey<Biome> createastronautics$biomeOf(ClientLevel level) {
        if (level.dimension() == ModDimensions.DEEP_SPACE) {
            return Biomes.THE_VOID;
        }
        if (level.dimension() == ModDimensions.MOON || level.dimension() == ModDimensions.MARS
                || level.dimension() == ModDimensions.MERCURY || level.dimension() == ModDimensions.VENUS) {
            return ResourceKey.create(Registries.BIOME,
                    ResourceLocation.fromNamespaceAndPath(CreateAstronautics.MODID, level.dimension().location().getPath()));
        }
        return null;
    }
}
