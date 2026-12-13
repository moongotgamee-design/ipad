package net.ipadmod;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class IPadModClient implements ClientModInitializer {
    public static final String MOD_ID = "ipadmod";
    public static KeyMapping OPEN_KEY;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        // Default key is I. Change it any time in Options > Controls > Key Binds > iPad Mod.
        OPEN_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.ipadmod.open",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_I,
                category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (OPEN_KEY.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    // Remember whether the key is still held so holding it doesn't instantly close the iPad.
                    client.gui.setScreen(new IPadScreen(OPEN_KEY.isDown()));
                }
            }
        });
    }
}
