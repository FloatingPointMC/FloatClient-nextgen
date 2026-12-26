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

import io.github.floatingpointmc.client.nextgen.module.impl.combat.KillAura;
import io.github.floatingpointmc.client.nextgen.ui.clickui.ClickUI;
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
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Arrays;
import java.util.Locale;

public final class TargetInfo {
    public static final int WIDTH = 178;
    public static final int HEIGHT = 54;
    private static final int PAD = 9;
    private static final int AVATAR_PX = 36;
    private static final int AVATAR_GAP = 9;
    private static final long LINGER_MS = 2500L;
    private static final float MAX_DISTANCE = 16f;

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
    private int lastArmor;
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
    private float cardLeft;
    private float cardTop;
    private float cardRight;
    private float cardBottom;

    public void onAttack(@NotNull LivingEntity target) {
        combatTarget = target;
        lastCombatMs = Util.getMillis();
    }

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
        presence = new Spring(0);
        healthSpring = new Spring(1);
        hurtSpring = new Spring(0);
        blockGlow = new Spring(0);
        damageTrail = 1f;
        lastFrameNs = System.nanoTime();
        progress = 0f;
    }

    public void tick(Minecraft mc) {
        LivingEntity target = resolveTarget(mc);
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

    public @Nullable OperationRenderState mask(GuiGraphicsExtractor g, Minecraft mc, float posX, float posY) {
        posX += (float) mc.getWindow().getGuiScaledWidth() / 2;
        posY += (float) mc.getWindow().getGuiScaledHeight() / 2;
        LivingEntity activeTarget = resolveTarget(mc);
        boolean wasHidden = progress <= 0.005f;
        progress = Math.clamp(presence.approach(activeTarget != null ? 1f : 0f), 0f, 1f);
        int alpha = Math.round(255 * progress);

        if (activeTarget != null) {
            boolean switched = activeTarget.getId() != lastTargetId;
            captureSnapshot(activeTarget, mc);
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

        if (alpha <= 1) {
            if (activeTarget == null) {
                renderTarget = null;
                lastPlayerSkin = null;
                lastTargetId = -1;
            }
            return null;
        }
        cardLeft = Math.clamp(posX, 0f, Math.max(0f, g.guiWidth() - WIDTH));
        float baseTop = Math.clamp(posY, 0f, Math.max(0f, g.guiHeight() - HEIGHT));
        cardTop = baseTop + (1f - progress) * 5f;
        cardRight = cardLeft + WIDTH;
        cardBottom = cardTop + HEIGHT;
        return RenderUtil.glassMask(g, cardLeft, cardTop, cardRight, cardBottom, GlassStyle.CARD, alpha);
    }

    public void draw(GuiGraphicsExtractor g, Minecraft mc) {
        int alpha = Math.round(255 * progress);
        if (alpha <= 1 || renderTarget == null) {
            return;
        }

        long nowNs = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0f, (nowNs - lastFrameNs) * 1e-9f));
        lastFrameNs = nowNs;

        int tint = MathUtil.reAlpha(Colors.HUD, Math.round((Colors.HUD >>> 24) * progress));
        RenderUtil.glass(g, cardLeft, cardTop, cardRight, cardBottom, GlassStyle.CARD, tint);

        LivingEntity liveTarget = resolveTarget(mc);
        float targetHurt = (liveTarget != null && liveTarget.hurtTime > 0)
                ? Math.clamp(liveTarget.hurtTime / 10f, 0f, 1f)
                : 0f;
        float hurt = Math.clamp(hurtSpring.approach(targetHurt), 0f, 1f);

        // Avatar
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
        float contentW = contentRight - contentX;

        int primary = MathUtil.reAlpha(Colors.PRIMARY, alpha);
        int secondary = MathUtil.reAlpha(Colors.SECONDARY, Math.round(alpha * 0.82f));
        int dividerColor = MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * progress));

        // Row 1 — Name + HP Readout
        float row1Y = cardTop + 8.5f;
        String hpVal = HP_FORMAT.format(lastHealth);
        String absVal = lastAbsorption > 0.05f ? " +" + HP_FORMAT.format(lastAbsorption) : "";
        String hpUnit = " HP";
        float hpValW = FontRegistry.GEIST_BOLD.width(hpVal, 4.6f);
        float absW = absVal.isEmpty() ? 0f : FontRegistry.GEIST_BOLD.width(absVal, 4.2f);
        float unitW = FontRegistry.GEIST.width(hpUnit, 3.4f);
        float hpStartX = contentRight - (hpValW + absW + unitW);

        String displayName = MediaHud.fitText(FontRegistry.GEIST_BOLD, lastName, 5.2f, Math.max(20f, hpStartX - contentX - 6f));
        FontRegistry.GEIST_BOLD.drawString(g, displayName, 5.2f, contentX, row1Y, primary, true);

        float hpBaselineOffset = (FontRegistry.GEIST_BOLD.height(displayName, 5.2f) - FontRegistry.GEIST_BOLD.height(hpVal, 4.6f)) * 0.5f;
        float hpY = row1Y + hpBaselineOffset;
        FontRegistry.GEIST_BOLD.drawString(g, hpVal, 4.6f, hpStartX, hpY, primary, true);
        float cursorX = hpStartX + hpValW;
        if (!absVal.isEmpty()) {
            float absY = hpY + (FontRegistry.GEIST_BOLD.height(hpVal, 4.6f) - FontRegistry.GEIST_BOLD.height(absVal, 4.2f)) * 0.65f;
            FontRegistry.GEIST_BOLD.drawString(g, absVal, 4.2f, cursorX, absY, MathUtil.reAlpha(ABSORPTION_COLOR, alpha), true);
            cursorX += absW;
        }
        float unitY = hpY + (FontRegistry.GEIST_BOLD.height(hpVal, 4.6f) - FontRegistry.GEIST.height(hpUnit, 3.4f)) * 0.72f;
        FontRegistry.GEIST.drawString(g, hpUnit, 3.4f, cursorX, unitY, secondary, true);

        // Row 2 — Smooth Dual-Layer Health Bar
        float barTop = cardTop + 21.5f;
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

        RenderUtil.drawRoundedRect(g, contentX, barTop, contentRight, barBottom, barRadius,
                MathUtil.reAlpha(TRACK_COLOR, Math.round((TRACK_COLOR >>> 24) * progress)));

        if (damageTrail > liveRatio + 0.005f) {
            float trailRight = contentX + Math.max(barH, contentW * damageTrail);
            RenderUtil.drawRoundedRect(g, contentX, barTop, Math.min(contentRight, trailRight), barBottom, barRadius,
                    MathUtil.reAlpha(DAMAGE_TRAIL_COLOR, Math.round((DAMAGE_TRAIL_COLOR >>> 24) * progress)));
        }

        if (liveRatio > 0.005f) {
            float fillRight = contentX + Math.max(barH, contentW * liveRatio);
            int hpRgb = healthColor(liveRatio);
            RenderUtil.drawRoundedRect(g, contentX, barTop, Math.min(contentRight, fillRight), barBottom, barRadius,
                    MathUtil.reAlpha(hpRgb, Math.round(0xEE * progress)));
        }

        if (lastAbsorption > 0.05f) {
            float absRatio = Math.clamp(lastAbsorption / Math.max(1f, lastMaxHealth), 0f, 1f);
            float absRight = contentX + Math.max(3f, contentW * absRatio);
            RenderUtil.drawRoundedRect(g, contentX, barTop, Math.min(contentRight, absRight), barTop + 1.5f, 0.75f,
                    MathUtil.reAlpha(ABSORPTION_COLOR, Math.round(0xE8 * progress)));
        }

        // Row 3 — Compact Telemetry Strip (ARMOR | BLOCK | DIST)
        float labelY = cardTop + 31.5f;
        float valueY = cardTop + 38.0f;
        int divTop = Math.round(cardTop + 32.5f);
        int divBottom = Math.round(cardTop + 44.5f);
        float colW = contentW / 3f;

        FontRegistry.GEIST.drawString(g, "ARMOR", 3.1f, contentX, labelY, secondary, true);
        FontRegistry.GEIST_BOLD.drawString(g, Integer.toString(lastArmor), 4.2f, contentX, valueY, primary, true);

        int div1X = Math.round(contentX + colW - 3f);
        g.fill(div1X, divTop, div1X + 1, divBottom, dividerColor);

        float col2X = contentX + colW + 3f;
        float blockActive = Math.clamp(blockGlow.approach(lastBlockRate > 0 ? 1f : 0f), 0f, 1f);
        int blockColor = MathUtil.reAlpha(MathUtil.interpolate(PRIMARY_COLOR, ACTIVE_COLOR, blockActive).getRGB(), alpha);
        FontRegistry.GEIST.drawString(g, "BLOCK", 3.1f, col2X, labelY, secondary, true);
        FontRegistry.GEIST_BOLD.drawString(g, lastBlockRate + "%", 4.2f, col2X, valueY, blockColor, true);

        int div2X = Math.round(contentX + colW * 2f - 1f);
        g.fill(div2X, divTop, div2X + 1, divBottom, dividerColor);

        float col3X = contentX + colW * 2f + 5f;
        FontRegistry.GEIST.drawString(g, "DIST", 3.1f, col3X, labelY, secondary, true);
        FontRegistry.GEIST_BOLD.drawString(g, DIST_FORMAT.format(lastDistance) + "m", 4.2f, col3X, valueY, primary, true);
    }

    private void captureSnapshot(LivingEntity target, Minecraft mc) {
        renderTarget = target;
        lastTargetId = target.getId();
        String raw = ChatFormatting.stripFormatting(target.getName().getString());
        lastName = (raw == null || raw.isBlank()) ? "Target" : raw.trim();
        lastMonogram = extractMonogram(lastName);
        lastHealth = Math.max(0f, target.getHealth());
        lastMaxHealth = Math.max(1f, target.getMaxHealth());
        lastAbsorption = Math.max(0f, target.getAbsorptionAmount());
        lastArmor = Math.max(0, target.getArmorValue());
        lastDistance = mc.player != null ? mc.player.distanceTo(target) : 0f;
        lastPlayerSkin = target instanceof AbstractClientPlayer player ? player.getSkin().body().texturePath() : null;
    }

    private @Nullable LivingEntity resolveTarget(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return null;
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
        if (mc.gui.screen() instanceof ChatScreen || mc.gui.screen() instanceof ClickUI) {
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
