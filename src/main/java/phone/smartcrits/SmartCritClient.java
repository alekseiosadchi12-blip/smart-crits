package phone.smartcrits;

import net.fabricmc.api.ClientModInitializer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;

import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;

import org.lwjgl.glfw.GLFW;

public final class SmartCritClient implements ClientModInitializer {
    private static boolean enabled = false;
    private static boolean playersOnly = false;

    private static KeyBinding menuKey;

    @Override
    public void onInitializeClient() {
        menuKey = KeyBindingHelper.registerKeyBinding(
            new KeyBinding(
                "Открыть Smart Crits",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                "Smart Crits"
            )
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.wasPressed()) {
                if (client.player != null
                        && !(client.currentScreen instanceof SettingsScreen)) {
                    client.setScreen(
                        new SettingsScreen(client.currentScreen)
                    );
                }
            }

            tryAttack(client);
        });

        ScreenEvents.AFTER_INIT.register(
            (client, screen, width, height) -> {
                if (screen instanceof GameMenuScreen) {
                    Screens.getButtons(screen).add(
                        ButtonWidget.builder(
                            Text.literal("Smart Crits"),
                            button -> client.setScreen(
                                new SettingsScreen(screen)
                            )
                        )
                        .dimensions(width - 112, 6, 106, 20)
                        .build()
                    );
                }
            }
        );
    }

    private static void tryAttack(MinecraftClient client) {
        if (!enabled
                || client.player == null
                || client.world == null
                || client.interactionManager == null
                || client.currentScreen != null
                || !client.isWindowFocused()) {
            return;
        }

        var player = client.player;

        if (!player.isAlive()
                || player.isSpectator()
                || player.isUsingItem()) {
            return;
        }

        // Ждём полного восстановления атаки.
        if (player.getAttackCooldownProgress(0.0F) < 1.0F) {
            return;
        }

        // На земле и при движении вверх не атакуем.
        if (player.isOnGround()
                || player.getVelocity().y >= 0.0
                || player.fallDistance <= 0.0F) {
            return;
        }

        // Условия, мешающие обычному критическому удару.
        if (player.isClimbing()
                || player.isTouchingWater()
                || player.isInLava()
                || player.hasVehicle()
                || player.isSprinting()
                || player.getAbilities().flying
                || player.isFallFlying()
                || player.hasStatusEffect(StatusEffects.BLINDNESS)
                || player.hasStatusEffect(StatusEffects.LEVITATION)) {
            return;
        }

        // Только цель непосредственно под прицелом.
        if (!(client.crosshairTarget instanceof EntityHitResult hit)) {
            return;
        }

        if (!(hit.getEntity() instanceof LivingEntity target)) {
            return;
        }

        if (target == player
                || !target.isAlive()
                || target.isRemoved()
                || target.isSpectator()
                || target instanceof ArmorStandEntity
                || !player.canSee(target)) {
            return;
        }

        if (playersOnly && !(target instanceof PlayerEntity)) {
            return;
        }

        // Не увеличиваем стандартную дальность взаимодействия.
        double reach = player.getEntityInteractionRange();

        double distanceSquared = target.getBoundingBox()
            .squaredMagnitude(player.getEyePos());

        if (distanceSquared > reach * reach) {
            return;
        }

        client.interactionManager.attackEntity(player, target);
        player.swingHand(Hand.MAIN_HAND);
    }

    private static final class SettingsScreen extends Screen {
        private final Screen parent;

        private SettingsScreen(Screen parent) {
            super(Text.literal("Smart Crits"));
            this.parent = parent;
        }

        private Text enabledLabel() {
            return Text.literal(
                "Триггербот: " + (enabled ? "ВКЛ" : "ВЫКЛ")
            );
        }

        private Text targetsLabel() {
            return Text.literal(
                "Цели: " + (
                    playersOnly
                        ? "только игроки"
                        : "игроки и мобы"
                )
            );
        }

        @Override
        protected void init() {
            int x = width / 2 - 110;
            int y = height / 2 - 30;

            addDrawableChild(
                ButtonWidget.builder(
                    enabledLabel(),
                    button -> {
                        enabled = !enabled;
                        button.setMessage(enabledLabel());
                    }
                )
                .dimensions(x, y, 220, 20)
                .build()
            );

            addDrawableChild(
                ButtonWidget.builder(
                    targetsLabel(),
                    button -> {
                        playersOnly = !playersOnly;
                        button.setMessage(targetsLabel());
                    }
                )
                .dimensions(x, y + 26, 220, 20)
                .build()
            );

            addDrawableChild(
                ButtonWidget.builder(
                    Text.literal("Готово"),
                    button -> close()
                )
                .dimensions(x, y + 60, 220, 20)
                .build()
            );
        }

        @Override
        public void render(
                DrawContext context,
                int mouseX,
                int mouseY,
                float delta) {

            renderBackground(context, mouseX, mouseY, delta);

            super.render(context, mouseX, mouseY, delta);

            context.drawCenteredTextWithShadow(
                textRenderer,
                title,
                width / 2,
                height / 2 - 78,
                0xFFFFFF
            );

            context.drawCenteredTextWithShadow(
                textRenderer,
                Text.literal("Только падение + готовая атака"),
                width / 2,
                height / 2 - 59,
                0xAAAAAA
            );
        }

        @Override
        public void close() {
            if (client != null) {
                client.setScreen(parent);
            }
        }
    }
}
