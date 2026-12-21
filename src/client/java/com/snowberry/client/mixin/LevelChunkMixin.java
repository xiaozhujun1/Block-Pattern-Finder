package com.snowberry.client.mixin;

import com.snowberry.client.SnowberryClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin {
	@Inject(method = "setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
	private void snowberry$onSetBlockState(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
		Level level = ((LevelChunk) (Object) this).getLevel();
		BlockState oldState = cir.getReturnValue();
		if (level instanceof ClientLevel clientLevel && oldState != null && oldState.getBlock() != state.getBlock()) {
			SnowberryClient.onBlockChanged(clientLevel, pos, oldState.getBlock(), state.getBlock());
		}
	}
}
