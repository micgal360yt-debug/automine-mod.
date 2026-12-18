package com.example.automine;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class AutoMineClient implements ClientModInitializer {
    private static final int PICKUP_WAIT = 12;
    private static final int TP_TIMEOUT = 20 * 15;
    private static final int WALK_TICKS = 20 * 2;
    private static final int PORTAL_WAIT = 20 * 8;
    private static final int EAT_INTERVAL = 20 * 60 * 3;
    private static final int EAT_TIMEOUT = 20 * 4;

    private static final List<Item> FOOD = List.of(
        Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_MUTTON,
        Items.COOKED_CHICKEN, Items.COOKED_RABBIT, Items.COOKED_COD,
        Items.COOKED_SALMON, Items.BREAD, Items.BAKED_POTATO, Items.CARROT,
        Items.GOLDEN_CARROT, Items.APPLE
    );

    private enum State { MINING, PICKUP, WAIT_HOME, TURN, DROP, TURN_BACK, WALK, WAIT_PORTAL, EAT }

    private static KeyBinding toggleKey;
    private boolean enabled;
    private boolean useSecondHome;
    private State state = State.MINING;
    private int eatTicks;
    private int stateTicks;
    private int previousSlot;
    private int foodLevelBeforeEating;
    private float originalYaw;
    private BlockPos target;
    private Vec3d positionBeforeHome;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.automine.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, KeyBinding.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        while (toggleKey.wasPressed()) {
            enabled = !enabled;
            resetKeys(client);
            state = State.MINING;
            eatTicks = 0;
            stateTicks = 0;
            target = null;
            if (client.player != null) {
                client.player.sendMessage(Text.literal("AutoMine: " + (enabled ? "ON" : "OFF")), true);
            }
        }

        ClientPlayerEntity player = client.player;
        if (!enabled || player == null || client.world == null || client.interactionManager == null) {
            if (player == null) resetKeys(client);
            return;
        }

        switch (state) {
            case MINING -> {
                client.options.attackKey.setPressed(true);
                eatTicks++;

                if (target != null && client.world.getBlockState(target).isAir()) {
                    target = null;
                    client.options.attackKey.setPressed(false);
                    stateTicks = 0;
                    state = State.PICKUP;
                    return;
                }

                if (client.crosshairTarget instanceof BlockHitResult hit
                    && hit.getType() == HitResult.Type.BLOCK
                    && client.world.getBlockState(hit.getBlockPos()).isOf(Blocks.OBSIDIAN)) {
                    target = hit.getBlockPos();
                }

                if (eatTicks >= EAT_INTERVAL) {
                    if (player.getHungerManager().getFoodLevel() >= 18) {
                        eatTicks = 0;
                    } else {
                        int slot = findFoodSlot(player);
                        if (slot < 0) {
                            eatTicks = 0;
                            player.sendMessage(Text.literal("AutoMine: brak jedzenia na pasku!"), true);
                        } else {
                            client.options.attackKey.setPressed(false);
                            previousSlot = player.getInventory().selectedSlot;
                            foodLevelBeforeEating = player.getHungerManager().getFoodLevel();
                            player.getInventory().selectedSlot = slot;
                            client.options.useKey.setPressed(true);
                            stateTicks = 0;
                            state = State.EAT;
                        }
                    }
                }
            }
            case PICKUP -> {
                if (++stateTicks >= PICKUP_WAIT) {
                    positionBeforeHome = player.getPos();
                    player.networkHandler.sendChatCommand(useSecondHome ? "home 2" : "home");
                    useSecondHome = !useSecondHome;
                    stateTicks = 0;
                    state = State.WAIT_HOME;
                }
            }
            case WAIT_HOME -> {
                stateTicks++;
                boolean moved = positionBeforeHome != null
                    && player.getPos().squaredDistanceTo(positionBeforeHome) > 4.0;
                if (moved || stateTicks >= TP_TIMEOUT) {
                    originalYaw = player.getYaw();
                    player.setYaw(originalYaw + 180.0f);
                    stateTicks = 0;
                    state = State.TURN;
                }
            }
            case TURN -> {
                if (++stateTicks >= 5) {
                    stateTicks = 0;
                    state = State.DROP;
                }
            }
            case DROP -> {
                if (++stateTicks % 4 == 0) {
                    int slot = findObsidianSlot(player);
                    if (slot < 0) {
                        state = State.TURN_BACK;
                        return;
                    }
                    // THROW z przyciskiem 1 wyrzuca cały stos z wybranego slotu.
                    client.interactionManager.clickSlot(
                        player.playerScreenHandler.syncId, slot, 1, SlotActionType.THROW, player);
                }
            }
            case TURN_BACK -> {
                player.setYaw(originalYaw);
                client.options.forwardKey.setPressed(true);
                stateTicks = 0;
                state = State.WALK;
            }
            case WALK -> {
                if (++stateTicks >= WALK_TICKS) {
                    client.options.forwardKey.setPressed(false);
                    stateTicks = 0;
                    state = State.WAIT_PORTAL;
                }
            }
            case WAIT_PORTAL -> {
                if (++stateTicks >= PORTAL_WAIT) {
                    target = null;
                    stateTicks = 0;
                    state = State.MINING;
                }
            }
            case EAT -> {
                stateTicks++;
                boolean finishedEating = player.getHungerManager().getFoodLevel() > foodLevelBeforeEating;
                if (finishedEating || stateTicks >= EAT_TIMEOUT) {
                    client.options.useKey.setPressed(false);
                    player.getInventory().selectedSlot = previousSlot;
                    eatTicks = 0;
                    stateTicks = 0;
                    state = State.MINING;
                }
            }
        }
    }

    private void resetKeys(MinecraftClient client) {
        client.options.attackKey.setPressed(false);
        client.options.useKey.setPressed(false);
        client.options.forwardKey.setPressed(false);
    }

    // Sloty ekwipunku gracza: 9-35, hotbar: 36-44.
    private int findObsidianSlot(ClientPlayerEntity player) {
        for (int slot = 9; slot <= 44; slot++) {
            if (player.playerScreenHandler.getSlot(slot).getStack().isOf(Items.OBSIDIAN)) return slot;
        }
        return -1;
    }

    private int findFoodSlot(ClientPlayerEntity player) {
        for (Item food : FOOD) {
            for (int hotbar = 0; hotbar < 9; hotbar++) {
                if (player.getInventory().getStack(hotbar).isOf(food)) return hotbar;
            }
        }
        return -1;
    }
}
