package net.multyfora.sta.vat;

import net.createmod.catnip.outliner.Outliner;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@OnlyIn(Dist.CLIENT)
public final class NozzleWrenchClient {

    private static final Object SELECTED = new Object();
    private static final Object TARGET = new Object();
    private static final int HOT = 0xE0483C;
    private static final int COLD = 0x3C8CE0;
    private static final int AIM = 0xF0F0F0;

    private NozzleWrenchClient() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(NozzleWrenchClient::onClientTick);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        BlockPos chosen = NozzleWrench.selected(mc.level, mc.player);
        if (chosen == null) {
            return;
        }
        BlockState state = mc.level.getBlockState(chosen);
        if (!NozzleWrench.isNozzle(state)) {
            return;
        }
        boolean hot = state.getValue(SteelVatBlock.PORT) == SteelVatStructure.Port.OUTPUT;
        Outliner.getInstance().showAABB(SELECTED, new AABB(chosen).inflate(1 / 32.0D))
                .colored(hot ? HOT : COLD)
                .lineWidth(1 / 16.0F);
        if (mc.hitResult instanceof BlockHitResult hit
                && NozzleWrench.canMoveTo(mc.level, chosen, hit.getBlockPos())) {
            Outliner.getInstance().showAABB(TARGET, new AABB(hit.getBlockPos()).inflate(1 / 64.0D))
                    .colored(AIM)
                    .lineWidth(1 / 32.0F);
        }
    }
}
