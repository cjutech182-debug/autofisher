package com.example.autofisher;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;

/**
 * Client-side auto fisher. Press the toggle key (default R) to switch it on/off.
 * While on: casts if no line is out, reels in when the bobber is yanked down
 * by a bite, then recasts. No mixins, it just does what a right-click would.
 */
public class AutoFisherClient implements ClientModInitializer {
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("autofisher", "main"));

    private static final double BITE_DIP = -0.12;  // bobber downward speed that counts as a bite
    private static final int MIN_HOOK_AGE = 40;    // ticks to ignore after casting (landing splash)
    private static final int REEL_COOLDOWN = 12;   // ticks to wait after reeling in (~0.6s)
    private static final int CAST_COOLDOWN = 30;   // ticks to wait after casting (~1.5s)
    private static final int MAX_WAIT = 20 * 90;   // reel in anyway if nothing bites for 90s

    private KeyMapping toggleKey;
    private boolean enabled = false;
    private int cooldown = 0;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autofisher.toggle",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_R,
                CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(Minecraft client) {
        LocalPlayer player = client.player;

        while (toggleKey.consumeClick()) {
            enabled = !enabled;
            cooldown = 0;
            if (player != null) {
                player.sendSystemMessage(Component.literal("Auto Fisher: " + (enabled ? "ON" : "OFF")));
            }
        }

        if (!enabled || player == null || client.gameMode == null || client.gui.screen() != null) return;
        if (cooldown > 0) { cooldown--; return; }

        InteractionHand hand = player.getMainHandItem().is(Items.FISHING_ROD) ? InteractionHand.MAIN_HAND
                : player.getOffhandItem().is(Items.FISHING_ROD) ? InteractionHand.OFF_HAND
                : null;
        if (hand == null) return; // not holding a rod: just wait

        var hook = player.fishing;
        if (hook == null) {
            useRod(client, player, hand);          // cast
            cooldown = CAST_COOLDOWN;
            return;
        }

        boolean bite = hook.tickCount > MIN_HOOK_AGE
                && hook.isInWater()
                && hook.getDeltaMovement().y < BITE_DIP;
        if (bite || hook.tickCount > MAX_WAIT) {
            useRod(client, player, hand);          // reel in; next tick(s) recast
            cooldown = REEL_COOLDOWN;
        }
    }

    private static void useRod(Minecraft client, LocalPlayer player, InteractionHand hand) {
        client.gameMode.useItem(player, hand);
        player.swing(hand);
    }
}
