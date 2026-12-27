/*
 * FloatClient-nextgen - A free auxiliary mod for Minecraft Java Edition.
 * Copyright (C) 2026  FloatingPoint-MC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.floatingpointmc.client.nextgen.module.impl.render.hud;

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.impl.combat.KillAura;
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout.*;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.player.InventoryUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class TargetInfo implements DraggableComponent {
    public static final int WIDTH = 204;
    public static final int HEIGHT = 60;
    private static final int PAD = 9;
    private static final int AVATAR_PX = 42;
    private static final int AVATAR_GAP = 9;
    private static final long LINGER_MS = 2500L;
    private static final float MAX_DISTANCE = 16f;
    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND
    };

    private static final DecimalFormat HP_FORMAT = new DecimalFormat("0.0", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final DecimalFormat DIST_FORMAT = new DecimalFormat("0.0", DecimalFormatSymbols.getInstance(Locale.ROOT));

    private static final Color PRIMARY_COLOR = new Color(Colors.PRIMARY, true);
    private static final Color ACTIVE_COLOR = new Color(Colors.CLICK_ACTIVE, true);
    private static final Color HEAD_WHITE = new Color(255, 255, 255, 255);
    private static final Color HEAD_HURT = new Color(255, 172, 184, 255);
    private static final Color AVATAR_OUTLINE = new Color(0x44FFFFFF, true);
    private static final Color AVATAR_HURT_OUTLINE = new Color(0xB0FF7A8A, true);
    private static final Color MOB_BG = new Color(0x3410121C, true);
    private static final Color MOB_HURT_BG = new Color(0x55FF6B7A, true);
    private static final Color MOB_OUTLINE = new Color(0x40FFFFFF, true);
    private static final Color HP_HIGH = new Color(0xFFB79EFF, true);
    private static final Color HP_MID = new Color(0xFFEEC47A, true);
    private static final Color HP_LOW = new Color(0xFFEA6E7E, true);
    private static final int ABSORPTION_COLOR = 0xFFF2CC7E;
    private static final int DAMAGE_TRAIL_COLOR = 0x8CEB7B8E;
    private static final int TRACK_COLOR = 0x36FFFFFF;
    private static final int SLOT_BG_FILLED = 0x2E10121C;
    private static final int SLOT_OUTLINE_FILLED = 0x34FFFFFF;
    private static final int SLOT_BG_EMPTY = 0x1A10121C;
    private static final int SLOT_OUTLINE_EMPTY = 0x16FFFFFF;

    private enum CombatAdvice {
        FIGHT("module.hud.targetinfo.fight", 0x2E5AD8A6, 0x886CE6B4, 0xFF9AF5CE),
        EVEN("module.hud.targetinfo.even", 0x2E9F85F7, 0x70B79EFF, 0xFFD9CFFF),
        RETREAT("module.hud.targetinfo.retreat", 0x36EA6E7E, 0x96FF8594, 0xFFFFA3AE);

        final String langKey;
        final int fill;
        final int outline;
        final int accent;

        CombatAdvice(String langKey, int fill, int outline, int accent) {
            this.langKey = langKey;
            this.fill = fill;
            this.outline = outline;
            this.accent = accent;
        }
    }

    private final CheckBox showEquipment = new CheckBox("showequipment", true);
    private final CheckBox showAdvice = new CheckBox("showadvice", true);
    private final List<Argument<?>> args = List.of(showEquipment, showAdvice);

    private @Nullable HudLayout parent;
    private final LayoutParams params = new LayoutParams();
    private boolean enabled = true;
    private Rect bounds = Rect.EMPTY;

    private final boolean[] blockWindow = new boolean[20];
    private int blockCursor;
    private int blockTicks;
    private int trackedEntityId = -1;

    private @Nullable LivingEntity combatTarget;
    private @Nullable LivingEntity renderTarget;
    private long lastCombatMs;

    private int lastTargetId = -1;
    private String lastName = "Target";
    private String lastMonogram = "T";
    private float lastHealth;
    private float lastMaxHealth = 20f;
    private float lastAbsorption;
    private final ItemStack[] lastEquipment = {
            ItemStack.EMPTY,
            ItemStack.EMPTY,
            ItemStack.EMPTY,
            ItemStack.EMPTY,
            ItemStack.EMPTY
    };
    private CombatAdvice advice = CombatAdvice.EVEN;
    private float lastDistance;
    private int lastBlockRate;
    private @Nullable Identifier lastPlayerSkin;

    private Spring presence = new Spring(0);
    private Spring healthSpring = new Spring(1);
    private Spring hurtSpring = new Spring(0);
    private Spring blockGlow = new Spring(0);
    private float damageTrail = 1f;
    private long lastFrameNs = System.nanoTime();

    private float progress;

    @Override
    public String id() {
        return "target_info";
    }

    @Override
    public String displayName() {
        return LanguageManager.get("module.hud.targetinfo");
    }

    @Override
    public List<Argument<?>> arguments() {
        return args;
    }

    @Override
    public @Nullable HudLayout parent() {
        return parent;
    }

    @Override
    public void setParent(@Nullable HudLayout parent) {
        this.parent = parent;
    }

    @Override
    public LayoutParams layoutParams() {
        return params;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) reset();
    }

    @Override
    public boolean isVisibleNow(HudContext ctx) {
        if (!enabled) return false;
        if (ctx.editMode()) return true;
        return resolveTarget(ctx.mc(), false) != null || (progress > 0.01f && renderTarget != null);
    }

    @Override
    public Rect bounds() {
        return bounds;
    }

    public void onAttack(@NotNull LivingEntity target) {
        combatTarget = target;
        lastCombatMs = Util.getMillis();
    }

    @Override
    public void reset() {
        combatTarget = null;
        renderTarget = null;
        lastTargetId = -1;
        lastPlayerSkin = null;
        trackedEntityId = -1;
        Arrays.fill(blockWindow, false);
        blockCursor = 0;
        blockTicks = 0;
        lastBlockRate = 0;
        Arrays.fill(lastEquipment, ItemStack.EMPTY);
        advice = CombatAdvice.EVEN;
        presence = new Spring(0);
        healthSpring = new Spring(1);
        hurtSpring = new Spring(0);
        blockGlow = new Spring(0);
        damageTrail = 1f;
        lastFrameNs = System.nanoTime();
        progress = 0f;
        bounds = Rect.EMPTY;
    }

    @Override
    public void tick(Minecraft mc) {
        if (!enabled) return;
        LivingEntity target = resolveTarget(mc, false);
        if (target == null) {
            if (trackedEntityId != -1 && renderTarget == null) {
                Arrays.fill(blockWindow, false);
                blockCursor = 0;
                blockTicks = 0;
                trackedEntityId = -1;
                lastBlockRate = 0;
            }
            return;
        }
        if (target.getId() != trackedEntityId) {
            Arrays.fill(blockWindow, false);
            blockCursor = 0;
            blockTicks = 0;
            trackedEntityId = target.getId();
        }
        if (blockWindow[blockCursor]) {
            blockTicks--;
        }
        boolean blocking = target.isBlocking() || (target.isUsingItem() && InventoryUtil.isSword(target.getUseItem()));
        blockWindow[blockCursor] = blocking;
        if (blocking) {
            blockTicks++;
        }
        blockCursor = (blockCursor + 1) % blockWindow.length;
        lastBlockRate = blockTicks * 5;
    }

    @Override
    public void measure(HudContext ctx, float maxWidth, float maxHeight) {
        LivingEntity activeTarget = enabled ? resolveTarget(ctx.mc(), ctx.editMode()) : null;
        boolean wasHidden = progress <= 0.005f;
        progress = Math.clamp(presence.approach(activeTarget != null ? 1f : 0f), 0f, 1f);
        int alpha = Math.round(255 * progress);

        if (activeTarget != null) {
            boolean switched = activeTarget.getId() != lastTargetId;
            captureSnapshot(activeTarget, ctx.mc(), switched);
            float targetRatio = Math.clamp(lastHealth / Math.max(1f, lastMaxHealth), 0f, 1f);
            if (switched) {
                damageTrail = targetRatio;
                if (wasHidden) {
                    healthSpring = new Spring(targetRatio);
                }
            }
        } else if (renderTarget != null && !renderTarget.isAlive()) {
            lastHealth = 0f;
        }

        if (alpha <= 1 && activeTarget == null) {
            renderTarget = null;
            lastPlayerSkin = null;
            lastTargetId = -1;
        }
    }

    @Override
    public float measuredWidth() {
        return WIDTH;
    }

    @Override
    public float measuredHeight() {
        return HEIGHT;
    }

    @Override
    public void layout(HudContext ctx, float x, float y, float width, float height) {
        bounds = new Rect(x, y, WIDTH, HEIGHT);
    }

    @Override
    public void collectMasks(HudContext ctx, List<OperationRenderState> masks) {
        int alpha = Math.round(255 * progress);
        if (!enabled || alpha <= 1 || renderTarget == null || bounds.isEmpty()) return;
        float top = bounds.y() + (1f - progress) * 5f;
        var mask = RenderUtil.glassMask(ctx.graphics(), bounds.x(), top, bounds.right(), top + HEIGHT, GlassStyle.CARD, alpha);
        if (mask != null) masks.add(mask);
    }

    @Override
    public void render(HudContext ctx) {
        int alpha = Math.round(255 * progress);
        if (!enabled || alpha <= 1 || renderTarget == null || bounds.isEmpty()) return;
        drawCard(ctx.graphics(), ctx.mc(), ctx.editMode(), alpha);
    }

    private void drawCard(GuiGraphicsExtractor g, Minecraft mc, boolean editMode, int alpha) {
        float cardLeft = bounds.x();
        float cardTop = bounds.y() + (1f - progress) * 5f;
        float cardRight = cardLeft + WIDTH;
        float cardBottom = cardTop + HEIGHT;

        long nowNs = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0f, (nowNs - lastFrameNs) * 1e-9f));
        lastFrameNs = nowNs;

        int tint = MathUtil.reAlpha(Colors.HUD, Math.round((Colors.HUD >>> 24) * progress));
        RenderUtil.glass(g, cardLeft, cardTop, cardRight, cardBottom, GlassStyle.CARD, tint);

        LivingEntity liveTarget = resolveTarget(mc, editMode);
        float targetHurt = (liveTarget != null && liveTarget.hurtTime > 0)
                ? Math.clamp(liveTarget.hurtTime / 10f, 0f, 1f)
                : 0f;
        float hurt = Math.clamp(hurtSpring.approach(targetHurt), 0f, 1f);

        float artX = cardLeft + PAD;
        float artY = cardTop + PAD;
        if (lastPlayerSkin != null) {
            int headColor = MathUtil.reAlpha(MathUtil.interpolate(HEAD_WHITE, HEAD_HURT, hurt * 0.65f).getRGB(), alpha);
            PlayerFaceExtractor.extractRenderState(g, lastPlayerSkin,
                    Math.round(artX), Math.round(artY), AVATAR_PX, true, false, headColor);
            Color baseOutline = MathUtil.interpolate(AVATAR_OUTLINE, AVATAR_HURT_OUTLINE, hurt);
            int outlineColor = MathUtil.reAlpha(baseOutline.getRGB(), Math.round(baseOutline.getAlpha() * progress));
            RenderUtil.drawRoundedOutline(g, artX, artY, artX + AVATAR_PX, artY + AVATAR_PX, 1f, 0.75f, outlineColor);
        } else {
            Color bg = MathUtil.interpolate(MOB_BG, MOB_HURT_BG, hurt);
            int bgColor = MathUtil.reAlpha(bg.getRGB(), Math.round(bg.getAlpha() * progress));
            RenderUtil.drawRoundedRect(g, artX, artY, artX + AVATAR_PX, artY + AVATAR_PX, GlassStyle.SMALL, bgColor);
            Color outline = MathUtil.interpolate(MOB_OUTLINE, AVATAR_HURT_OUTLINE, hurt);
            int outlineColor = MathUtil.reAlpha(outline.getRGB(), Math.round(outline.getAlpha() * progress));
            RenderUtil.drawRoundedOutline(g, artX, artY, artX + AVATAR_PX, artY + AVATAR_PX, GlassStyle.SMALL, 0.75f, outlineColor);
            float monoW = FontRegistry.GEIST_BOLD.width(lastMonogram, 11f);
            float monoH = FontRegistry.GEIST_BOLD.height(lastMonogram, 11f);
            FontRegistry.GEIST_BOLD.drawString(g, lastMonogram, 11f,
                    artX + (AVATAR_PX - monoW) * 0.5f,
                    artY + (AVATAR_PX - monoH) * 0.5f,
                    MathUtil.reAlpha(Colors.PRIMARY, alpha), true);
        }

        float contentX = artX + AVATAR_PX + AVATAR_GAP;
        float contentRight = cardRight - PAD;
        int primary = MathUtil.reAlpha(Colors.PRIMARY, alpha);
        int secondary = MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.82f));
        int dividerColor = MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress));

        // Row 1 — Name + Combat Advice Pill
        float row1Y = cardTop + 8.5f;
        float nameMaxW = contentRight - contentX;
        if (showAdvice.getValue()) {
            String badgeText = LanguageManager.get(advice.langKey);
            float badgeTextW = FontRegistry.GEIST_BOLD.width(badgeText, 3.5f);
            float pillW = 5f + 3f + 3.5f + badgeTextW + 5f;
            float pillH = 11f;
            float pillLeft = contentRight - pillW;
            float pillTop = cardTop + 7.5f;

            RenderUtil.drawRoundedRect(g, pillLeft, pillTop, contentRight, pillTop + pillH, 5.5f,
                    MathUtil.reAlpha(advice.fill, Math.round((advice.fill >>> 24) * progress)));
            RenderUtil.drawRoundedOutline(g, pillLeft, pillTop, contentRight, pillTop + pillH, 5.5f, 0.75f,
                    MathUtil.reAlpha(advice.outline, Math.round((advice.outline >>> 24) * progress)));
            RenderUtil.drawRoundedRect(g, pillLeft + 5f, pillTop + 4f, pillLeft + 8f, pillTop + 7f, 1.5f,
                    MathUtil.reAlpha(advice.accent, alpha));
            float badgeTextH = FontRegistry.GEIST_BOLD.height(badgeText, 3.5f);
            FontRegistry.GEIST_BOLD.drawString(g, badgeText, 3.5f, pillLeft + 11.5f,
                    pillTop + (pillH - badgeTextH) * 0.5f, MathUtil.reAlpha(advice.accent, alpha), true);
            nameMaxW = Math.max(20f, pillLeft - contentX - 6f);
        }

        String displayName = MediaHud.fitText(FontRegistry.GEIST_BOLD, lastName, 5.2f, nameMaxW);
        FontRegistry.GEIST_BOLD.drawString(g, displayName, 5.2f, contentX, row1Y, primary, true);

        // Row 2 — Dual-Layer Health Bar + Inline HP Readout
        String hpVal = HP_FORMAT.format(lastHealth);
        String absVal = lastAbsorption > 0.05f ? " +" + HP_FORMAT.format(lastAbsorption) : "";
        float hpValW = FontRegistry.GEIST_BOLD.width(hpVal, 4.3f);
        float absW = absVal.isEmpty() ? 0f : FontRegistry.GEIST_BOLD.width(absVal, 3.9f);
        float hpStartX = contentRight - (hpValW + absW);
        float hpY = cardTop + 21.5f;

        FontRegistry.GEIST_BOLD.drawString(g, hpVal, 4.3f, hpStartX, hpY, primary, true);
        if (!absVal.isEmpty()) {
            float absY = hpY + (FontRegistry.GEIST_BOLD.height(hpVal, 4.3f) - FontRegistry.GEIST_BOLD.height(absVal, 3.9f)) * 0.65f;
            FontRegistry.GEIST_BOLD.drawString(g, absVal, 3.9f, hpStartX + hpValW, absY,
                    MathUtil.reAlpha(ABSORPTION_COLOR, alpha), true);
        }

        float barLeft = contentX;
        float barRight = Math.max(contentX + 24f, hpStartX - 6f);
        float barW = barRight - barLeft;
        float barTop = cardTop + 23.0f;
        float barH = 4.5f;
        float barBottom = barTop + barH;
        float barRadius = 2.25f;

        float targetRatio = Math.clamp(lastHealth / Math.max(1f, lastMaxHealth), 0f, 1f);
        float liveRatio = Math.clamp(healthSpring.approach(targetRatio), 0f, 1f);
        if (liveRatio >= damageTrail) {
            damageTrail = liveRatio;
        } else {
            damageTrail += (liveRatio - damageTrail) * (1f - (float) Math.exp(-5.5f * dt));
        }

        RenderUtil.drawRoundedRect(g, barLeft, barTop, barRight, barBottom, barRadius,
                MathUtil.reAlpha(TRACK_COLOR, Math.round((TRACK_COLOR >>> 24) * progress)));

        if (damageTrail > liveRatio + 0.005f) {
            float trailRight = barLeft + Math.max(barH, barW * damageTrail);
            RenderUtil.drawRoundedRect(g, barLeft, barTop, Math.min(barRight, trailRight), barBottom, barRadius,
                    MathUtil.reAlpha(DAMAGE_TRAIL_COLOR, Math.round((DAMAGE_TRAIL_COLOR >>> 24) * progress)));
        }

        if (liveRatio > 0.005f) {
            float fillRight = barLeft + Math.max(barH, barW * liveRatio);
            int hpRgb = healthColor(liveRatio);
            RenderUtil.drawRoundedRect(g, barLeft, barTop, Math.min(barRight, fillRight), barBottom, barRadius,
                    MathUtil.reAlpha(hpRgb, Math.round(0xEE * progress)));
        }

        if (lastAbsorption > 0.05f) {
            float absRatio = Math.clamp(lastAbsorption / Math.max(1f, lastMaxHealth), 0f, 1f);
            float absRight = barLeft + Math.max(3f, barW * absRatio);
            RenderUtil.drawRoundedRect(g, barLeft, barTop, Math.min(barRight, absRight), barTop + 1.5f, 0.75f,
                    MathUtil.reAlpha(ABSORPTION_COLOR, Math.round(0xE8 * progress)));
        }

        // Row 3 — Worn Equipment Strip + Block/Dist Readout
        float blockActive = Math.clamp(blockGlow.approach(lastBlockRate > 0 ? 1f : 0f), 0f, 1f);
        int blockColor = MathUtil.reAlpha(MathUtil.interpolate(PRIMARY_COLOR, ACTIVE_COLOR, blockActive).getRGB(), alpha);
        String blkLabel = "BLK ";
        String blkVal = lastBlockRate + "%";
        String distVal = DIST_FORMAT.format(lastDistance) + "m";

        if (showEquipment.getValue()) {
            float slotSize = 15f;
            float slotTop = cardTop + 35.5f;
            float slotRadius = 3.5f;
            for (int i = 0; i < EQUIP_SLOTS.length; i++) {
                float slotX = i < 4 ? (contentX + i * 17f) : (contentX + 73f);
                if (i == 4) {
                    int divX = Math.round(contentX + 69.5f);
                    g.fill(divX, Math.round(slotTop + 2.5f), divX + 1, Math.round(slotTop + 12.5f), dividerColor);
                }
                ItemStack stack = lastEquipment[i];
                boolean filled = !stack.isEmpty();
                int bgCol = filled ? SLOT_BG_FILLED : SLOT_BG_EMPTY;
                int outCol = filled ? SLOT_OUTLINE_FILLED : SLOT_OUTLINE_EMPTY;
                RenderUtil.drawRoundedRect(g, slotX, slotTop, slotX + slotSize, slotTop + slotSize, slotRadius,
                        MathUtil.reAlpha(bgCol, Math.round((bgCol >>> 24) * progress)));
                RenderUtil.drawRoundedOutline(g, slotX, slotTop, slotX + slotSize, slotTop + slotSize, slotRadius, 0.75f,
                        MathUtil.reAlpha(outCol, Math.round((outCol >>> 24) * progress)));

                if (filled && progress > 0.35f) {
                    float itemScale = 0.75f * (0.65f + 0.35f * progress);
                    float drawX = slotX + (slotSize - 16f * itemScale) * 0.5f;
                    float drawY = slotTop + (slotSize - 16f * itemScale) * 0.5f;
                    var pose = g.pose();
                    pose.pushMatrix();
                    try {
                        pose.translate(drawX, drawY).scale(itemScale);
                        g.fakeItem(stack, 0, 0);
                    } finally {
                        pose.popMatrix();
                    }
                }

                if (filled && stack.isDamaged() && stack.getMaxDamage() > 0) {
                    float durRatio = Math.clamp(1f - (float) stack.getDamageValue() / stack.getMaxDamage(), 0f, 1f);
                    float durLeft = slotX + 2f;
                    float durRight = durLeft + (slotSize - 4f) * durRatio;
                    RenderUtil.drawRoundedRect(g, durLeft, slotTop + slotSize - 2f, durRight, slotTop + slotSize - 1f, 0.5f,
                            MathUtil.reAlpha(healthColor(durRatio), Math.round(0xEE * progress)));
                }
            }

            float blkValW = FontRegistry.GEIST_BOLD.width(blkVal, 3.8f);
            float blkLblW = FontRegistry.GEIST.width(blkLabel, 3.3f);
            float blkStartX = contentRight - (blkLblW + blkValW);
            FontRegistry.GEIST.drawString(g, blkLabel, 3.3f, blkStartX, cardTop + 35.5f, secondary, true);
            FontRegistry.GEIST_BOLD.drawString(g, blkVal, 3.8f, blkStartX + blkLblW, cardTop + 35.0f, blockColor, true);

            float distW = FontRegistry.GEIST.width(distVal, 3.8f);
            FontRegistry.GEIST.drawString(g, distVal, 3.8f, contentRight - distW, cardTop + 43.0f, secondary, true);
        } else {
            float blkLblW = FontRegistry.GEIST.width("BLOCK ", 3.6f);
            FontRegistry.GEIST.drawString(g, "BLOCK ", 3.6f, contentX, cardTop + 39.0f, secondary, true);
            FontRegistry.GEIST_BOLD.drawString(g, blkVal, 4.4f, contentX + blkLblW, cardTop + 38.2f, blockColor, true);
            float distW = FontRegistry.GEIST_BOLD.width(distVal, 4.4f);
            FontRegistry.GEIST.drawString(g, "DIST ", 3.6f,
                    contentRight - distW - FontRegistry.GEIST.width("DIST ", 3.6f), cardTop + 39.0f, secondary, true);
            FontRegistry.GEIST_BOLD.drawString(g, distVal, 4.4f, contentRight - distW, cardTop + 38.2f, primary, true);
        }
    }

    private void captureSnapshot(LivingEntity target, Minecraft mc, boolean switched) {
        renderTarget = target;
        lastTargetId = target.getId();
        String raw = ChatFormatting.stripFormatting(target.getName().getString());
        lastName = (raw == null || raw.isBlank()) ? "Target" : raw.trim();
        lastMonogram = extractMonogram(lastName);
        lastHealth = Math.max(0f, target.getHealth());
        lastMaxHealth = Math.max(1f, target.getMaxHealth());
        lastAbsorption = Math.max(0f, target.getAbsorptionAmount());
        lastDistance = mc.player != null ? mc.player.distanceTo(target) : 0f;
        lastPlayerSkin = target instanceof AbstractClientPlayer player ? player.getSkin().body().texturePath() : null;
        for (int i = 0; i < EQUIP_SLOTS.length; i++) {
            ItemStack current = target.getItemBySlot(EQUIP_SLOTS[i]);
            if (!ItemStack.matches(lastEquipment[i], current)) {
                lastEquipment[i] = current.isEmpty() ? ItemStack.EMPTY : current.copy();
            }
        }
        advice = evaluateAdvice(mc, target, switched ? null : advice);
    }

    private static CombatAdvice evaluateAdvice(Minecraft mc, LivingEntity target, @Nullable CombatAdvice previous) {
        LocalPlayer self = mc.player;
        ClientLevel level = mc.level;
        if (self == null || level == null || target == self) {
            return CombatAdvice.EVEN;
        }
        float selfHp = Math.max(0f, self.getHealth());
        float selfAbs = Math.max(0f, self.getAbsorptionAmount());
        float targetHp = Math.max(0f, target.getHealth());

        if ((selfHp <= 5.0f && targetHp > 4.0f) || (selfHp <= 7.0f && (selfHp + selfAbs) < targetHp * 0.55f)) {
            return CombatAdvice.RETREAT;
        }
        if (targetHp <= 5.0f && selfHp > 5.0f) {
            return CombatAdvice.FIGHT;
        }

        float selfEffHp = effectiveHp(self, level) + hotbarHealBonus(self);
        float targetEffHp = effectiveHp(target, level);
        float selfOffense = offensePower(self, level, true);
        float targetOffense = offensePower(target, level, false);

        float selfTtk = selfEffHp / Math.max(1f, targetOffense);
        float targetTtk = targetEffHp / Math.max(1f, selfOffense);
        float advantage = selfTtk / Math.max(0.1f, targetTtk);

        float retreatThresh = previous == CombatAdvice.RETREAT ? 0.86f : 0.78f;
        float fightThresh = previous == CombatAdvice.FIGHT ? 1.14f : 1.22f;
        if (advantage < retreatThresh) {
            return CombatAdvice.RETREAT;
        }
        if (advantage >= fightThresh && selfHp > 6.0f) {
            return CombatAdvice.FIGHT;
        }
        return CombatAdvice.EVEN;
    }

    private static float effectiveHp(LivingEntity entity, ClientLevel level) {
        float pool = Math.max(0f, entity.getHealth()) + Math.max(0f, entity.getAbsorptionAmount());
        float armor = Math.max(0f, entity.getArmorValue());
        float toughness = entity.getAttributes().hasAttribute(Attributes.ARMOR_TOUGHNESS)
                ? (float) entity.getAttributeValue(Attributes.ARMOR_TOUGHNESS)
                : 0f;
        float effArmor = Math.max(armor * 0.2f, armor - 8f / (2f + toughness * 0.25f));
        float armorReduction = Math.min(20f, effArmor) * 0.04f;

        int protLevels = 0;
        try {
            var protection = level.registryAccess().getOrThrow(Enchantments.PROTECTION);
            for (int i = 0; i < 4; i++) {
                ItemStack piece = entity.getItemBySlot(EQUIP_SLOTS[i]);
                if (!piece.isEmpty()) {
                    protLevels += EnchantmentHelper.getItemEnchantmentLevel(protection, piece);
                }
            }
        } catch (RuntimeException _) {
            // Ignore missing registry entry.
        }
        float protReduction = Math.min(20, protLevels) * 0.04f;

        float resReduction = 0f;
        MobEffectInstance resistance = entity.getEffect(MobEffects.RESISTANCE);
        if (resistance != null) {
            resReduction = Math.min(0.8f, (resistance.getAmplifier() + 1) * 0.2f);
        }

        float dmgMult = Math.max(0.12f, (1f - armorReduction) * (1f - protReduction) * (1f - resReduction));
        float eff = pool / dmgMult;
        if (entity.hasEffect(MobEffects.REGENERATION)) {
            eff *= 1.12f;
        }
        if (entity.hasEffect(MobEffects.POISON) || entity.hasEffect(MobEffects.WITHER)) {
            eff *= 0.88f;
        }
        return eff;
    }

    private static float hotbarHealBonus(LocalPlayer player) {
        if (player.getHealth() <= 5f) {
            return 0f;
        }
        float bonus = 0f;
        var inv = player.getInventory();
        for (int i = 0; i < 9; i++) {
            bonus = Math.max(bonus, reserveValue(inv.getItem(i)));
        }
        bonus = Math.max(bonus, reserveValue(inv.getItem(40)));
        return bonus;
    }

    private static float reserveValue(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0f;
        }
        if (stack.is(Items.TOTEM_OF_UNDYING) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            return 10f;
        }
        if (stack.is(Items.GOLDEN_APPLE)) {
            return 6f;
        }
        return 0f;
    }

    private static float offensePower(LivingEntity entity, ClientLevel level, boolean checkHotbar) {
        float attrDmg = entity.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)
                ? (float) entity.getAttributeValue(Attributes.ATTACK_DAMAGE)
                : 1.0f;
        float damage = Math.max(attrDmg, weaponDamage(entity.getItemBySlot(EquipmentSlot.MAINHAND), level));
        if (checkHotbar && entity instanceof LocalPlayer player) {
            int bestSword = InventoryUtil.findBestSword(-1, true);
            if (bestSword >= 0) {
                damage = Math.max(damage, weaponDamage(player.getInventory().getItem(bestSword), level));
            }
        }
        MobEffectInstance strength = entity.getEffect(MobEffects.STRENGTH);
        if (strength != null) {
            damage += 3f * (strength.getAmplifier() + 1);
        }
        MobEffectInstance weakness = entity.getEffect(MobEffects.WEAKNESS);
        if (weakness != null) {
            damage -= 4f * (weakness.getAmplifier() + 1);
        }
        return Math.max(1.0f, damage);
    }

    private static float weaponDamage(ItemStack stack, ClientLevel level) {
        if (stack.isEmpty()) {
            return 1.0f;
        }
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        float base = (float) modifiers.compute(Attributes.ATTACK_DAMAGE, 1.0, EquipmentSlot.MAINHAND);
        float sharp = 0f;
        try {
            sharp = EnchantmentHelper.getItemEnchantmentLevel(
                    level.registryAccess().getOrThrow(Enchantments.SHARPNESS), stack) * 1.25f;
        } catch (RuntimeException _) {
            // Ignore missing registry entry.
        }
        return Math.max(1.0f, base + sharp);
    }

    private @Nullable LivingEntity resolveTarget(Minecraft mc, boolean editMode) {
        if (mc.player == null || mc.level == null) {
            return null;
        }
        if (editMode) {
            return mc.player;
        }
        if (KillAura.enabled && KillAura.focusedEntity instanceof LivingEntity living && living.isAlive()) {
            combatTarget = living;
            lastCombatMs = Util.getMillis();
            return living;
        }
        if (combatTarget != null) {
            if (!combatTarget.isRemoved()
                    && combatTarget.level() == mc.level
                    && combatTarget.isAlive()
                    && (Util.getMillis() - lastCombatMs) <= LINGER_MS
                    && mc.player.distanceTo(combatTarget) <= MAX_DISTANCE) {
                return combatTarget;
            }
            combatTarget = null;
        }
        if (mc.gui.screen() instanceof ChatScreen) {
            return mc.player;
        }
        return null;
    }

    private static int healthColor(float ratio) {
        if (ratio >= 0.55f) {
            return HP_HIGH.getRGB();
        }
        if (ratio <= 0.30f) {
            float t = Math.clamp(ratio / 0.30f, 0f, 1f);
            return MathUtil.interpolate(HP_LOW, HP_MID, t).getRGB();
        }
        float t = Math.clamp((ratio - 0.30f) / 0.25f, 0f, 1f);
        return MathUtil.interpolate(HP_MID, HP_HIGH, t).getRGB();
    }

    private static String extractMonogram(String name) {
        for (int i = 0; i < name.length(); ) {
            int cp = name.codePointAt(i);
            if (!Character.isWhitespace(cp)) {
                return new String(Character.toChars(cp)).toUpperCase(Locale.ROOT);
            }
            i += Character.charCount(cp);
        }
        return "T";
    }
}
