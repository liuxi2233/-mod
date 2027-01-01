package com.xiaojing.wheelcha.altar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * 祭坛方块：手持指定祭品右键 → 消耗祭品 → 在祭坛上方召唤对应 BOSS。
 * <p>
 * 初始化顺序坑：Block 构造时 EntityType 可能尚未注册，所以存 ResourceLocation，召唤时再懒取。
 */
public class AltarBlock extends Block {

    private final Item offering;
    private final ResourceLocation bossTypeId;
    private final SoundEvent summonSound;
    private final float particleR, particleG, particleB;

    public AltarBlock(Properties props, Item offering, ResourceLocation bossTypeId,
                       SoundEvent summonSound, float r, float g, float b) {
        super(props);
        this.offering = offering;
        this.bossTypeId = bossTypeId;
        this.summonSound = summonSound;
        this.particleR = r;
        this.particleG = g;
        this.particleB = b;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, net.minecraft.world.phys.BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS; // 客户端只播动画，逻辑在服务端
        }

        ItemStack held = player.getItemInHand(hand);
        if (!held.is(this.offering)) {
            // 错误物品：提示
            player.displayClientMessage(
                Component.translatable("block.wheelcha." + this.bossTypeId.getPath() + "_altar.needs",
                    Component.translatable(this.offering.getDescriptionId())),
                true
            );
            return InteractionResult.FAIL;
        }

        // 找生成点：祭坛上方 1~3 格，用 AABB 碰撞检测
        BlockPos spawnPos = null;
        EntityType<?> entityType = ForgeRegistries.ENTITY_TYPES.getValue(this.bossTypeId);
        if (entityType == null) {
            player.displayClientMessage(Component.literal("祭坛损坏：找不到 BOSS 类型"), true);
            return InteractionResult.FAIL;
        }

        for (int dy = 1; dy <= 3; dy++) {
            BlockPos tryPos = pos.above(dy);
            AABB box = new AABB(tryPos).expandTowards(1, 2, 1); // BOSS 高度约 2~3 格
            List<?> entities = level.getEntities(null, box);
            if (entities.isEmpty() && level.isEmptyBlock(tryPos) && level.isEmptyBlock(tryPos.above())) {
                spawnPos = tryPos;
                break;
            }
        }

        if (spawnPos == null) {
            player.displayClientMessage(Component.literal("上方空间不足，无法召唤"), true);
            return InteractionResult.FAIL;
        }

        // 消耗祭品
        held.shrink(1);

        // 生成 BOSS
        var entity = entityType.create(level);
        if (entity == null) {
            player.displayClientMessage(Component.literal("召唤失败：实体创建失败"), true);
            return InteractionResult.FAIL;
        }
        entity.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, player.getYRot(), 0);
        level.addFreshEntity(entity);

        // 粒子效果（BOSS 点缀色 Dust 爆发）
        if (level instanceof ServerLevel serverLevel) {
            // HSB → RGB → Vector3f（归一化 0~1）
            int rgb = java.awt.Color.HSBtoRGB(this.particleR, 0.8F, this.particleB) | 0xFF000000;
            float r = ((rgb >> 16) & 0xFF) / 255.0F;
            float g = ((rgb >> 8) & 0xFF) / 255.0F;
            float b = (rgb & 0xFF) / 255.0F;
            serverLevel.sendParticles(
                new net.minecraft.core.particles.DustParticleOptions(
                    new org.joml.Vector3f(r, g, b),
                    2.0F
                ),
                spawnPos.getX() + 0.5, spawnPos.getY() + 1, spawnPos.getZ() + 0.5,
                40, 0.5, 1.0, 0.5, 0.05
            );
            // 音效
            level.playSound(null, spawnPos, this.summonSound, SoundSource.BLOCKS, 1.0F, 1.0F);
        }

        return InteractionResult.SUCCESS;
    }

    @Override
    public SoundType getSoundType(BlockState state) {
        return SoundType.STONE;
    }

    @Override
    public float getExplosionResistance() {
        return 10.0F;
    }
}