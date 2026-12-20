package ru.visualsplus;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.visualsplus.gui.ClickGuiScreen;
import ru.visualsplus.gui.MenuSettings;
import ru.visualsplus.module.ModuleManager;

public class VisualsPlusClient implements ClientModInitializer {
    public static final String MOD_ID = "visualsplus";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static KeyBinding clickGuiKey;
    private static int syncedMenuKey = GLFW.GLFW_KEY_RIGHT_SHIFT;

    @Override
    public void onInitializeClient() {
        ModuleManager.init();

        clickGuiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.visualsplus.clickgui",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                "category.visualsplus"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // Keep the key binding in sync with the configurable Menu Key setting.
            int configuredKey = MenuSettings.get().menuKey.getKey();
            if (configuredKey != syncedMenuKey) {
                syncedMenuKey = configuredKey;
                clickGuiKey.setBoundKey(InputUtil.Type.KEYSYM.createFromCode(configuredKey));
            }

            while (clickGuiKey.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    client.setScreen(new ClickGuiScreen());
                }
            }
            ModuleManager.onTick(client);
        });

        WorldRenderEvents.LAST.register(ModuleManager::onWorldRender);
        HudRenderCallback.EVENT.register(ModuleManager::onHudRender);

        // Flush enabled states, settings and HUD positions when the game shuts down
        // and whenever the player disconnects from a world/server.
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ModuleManager.saveConfig());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ModuleManager.saveConfig());

        // AttackEntityCallback is fired on both sides; only the client one matters here.
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient() && entity instanceof LivingEntity living) {
                ModuleManager.onAttack(living);
            }
            return ActionResult.PASS;
        });
    }
}
