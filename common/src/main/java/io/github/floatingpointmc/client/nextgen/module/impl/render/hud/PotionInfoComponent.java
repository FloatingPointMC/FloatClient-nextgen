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
import io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout.*;
import io.github.floatingpointmc.client.nextgen.ui.clickui.Colors;
import io.github.floatingpointmc.client.nextgen.ui.component.GlassStyle;
import io.github.floatingpointmc.client.nextgen.ui.component.Spring;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.util.math.MathUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.core.Holder;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.util.*;

public final class PotionInfoComponent implements DraggableComponent {
    private static final float PAD_X = 9f;
    private static final float PAD_Y = 7f;
    private static final float ROW_H_WITH_BAR = 22f;
    private static final float ROW_H_COMPACT = 19f;
    private static final float ROW_GAP = 4f;
    private static final float ICON_BOX = 18f;
    private static final int ICON_PX = 12;
    private static final float MIN_W = 132f;
    private static final float MAX_W = 196f;
    private static final float NAME_SIZE = 4.6f;
    private static final float TIME_SIZE = 4.4f;
    private static final int EXPIRING_TICKS = 200;
    private static final int HARMFUL_COLOR = 0xFFEA6E7E;
    private static final Color PRIMARY_COLOR = new Color(Colors.PRIMARY, true);
    private static final Color EXPIRING_A = new Color(0xFFEEC47A, true);
    private static final Color EXPIRING_B = new Color(0xFFEA6E7E, true);
    private static final Color ICON_WELL_BASE = new Color(0x2210121C, true);

    private record EffectRow(Holder<MobEffect> holder, String name, String timeText,
                             int durationTicks, float ratio, int colorRgb,
                             boolean harmful, boolean expiring, boolean infinite) {}

    private final CheckBox showBar = new CheckBox("showpotionbar", true);
    private final CheckBox showIcon = new CheckBox("showpotionicon", true);
    private final CheckBox sortByDuration = new CheckBox("sortbyduration", true);
    private final List<Argument<?>> args = List.of(showBar, showIcon, sortByDuration);

    private @Nullable HudLayout parent;
    private final LayoutParams params = new LayoutParams();
    private boolean enabled = true;
    private Rect bounds = Rect.EMPTY;

    private final Map<Holder<MobEffect>, Integer> peakDurations = new HashMap<>();
    private final List<EffectRow> cachedRows = new ArrayList<>();
    private Spring presence = new Spring(0);
    private @Nullable Spring widthSpring;
    private @Nullable Spring heightSpring;
    private float progress;
    private float measuredW;
    private float measuredH;

    @Override
    public String id() {
        return "potion_info";
    }

    @Override
    public String displayName() {
        return LanguageManager.get("hud.component.potion_info");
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
    public void reset() {
        peakDurations.clear();
        cachedRows.clear();
        presence = new Spring(0);
        widthSpring = null;
        heightSpring = null;
        progress = 0f;
        measuredW = 0f;
        measuredH = 0f;
        bounds = Rect.EMPTY;
    }

    @Override
    public boolean isVisibleNow(HudContext ctx) {
        if (!enabled) return false;
        if (ctx.editMode()) return true;
        return hasActiveIconEffect(ctx.mc()) || (progress > 0.01f && !cachedRows.isEmpty());
    }

    @Override
    public Rect bounds() {
        return bounds;
    }

    private static boolean hasActiveIconEffect(Minecraft mc) {
        if (mc.player == null) return false;
        for (MobEffectInstance inst : mc.player.getActiveEffects()) {
            if (inst.showIcon()) return true;
        }
        return false;
    }

    @Override
    public void measure(HudContext ctx, float maxWidth, float maxHeight) {
        if (!enabled) {
            measuredW = 0f;
            measuredH = 0f;
            return;
        }

        List<EffectRow> live = collectRows(ctx.mc());
        if (live.isEmpty() && ctx.editMode()) {
            live = previewRows();
        }

        boolean hasLive = !live.isEmpty();
        boolean wasHidden = progress <= 0.01f;
        if (hasLive) {
            cachedRows.clear();
            cachedRows.addAll(live);
        }

        progress = Math.clamp(presence.approach(hasLive ? 1f : 0f), 0f, 1f);
        if (!hasLive && progress <= 0.01f) {
            cachedRows.clear();
            measuredW = 0f;
            measuredH = 0f;
            widthSpring = null;
            heightSpring = null;
            return;
        }

        float rowH = showBar.getValue() ? ROW_H_WITH_BAR : ROW_H_COMPACT;
        float iconReserve = showIcon.getValue() ? ICON_BOX + 7f : 0f;
        float contentW = 0f;
        for (EffectRow row : cachedRows) {
            float nw = FontRegistry.GEIST_BOLD.width(row.name, NAME_SIZE);
            float tw = FontRegistry.GEIST_BOLD.width(row.timeText, TIME_SIZE);
            contentW = Math.max(contentW, iconReserve + nw + 12f + tw);
        }

        float targetW = Math.clamp(contentW + PAD_X * 2f, MIN_W, Math.max(MIN_W, Math.min(MAX_W, maxWidth)));
        float targetH = PAD_Y * 2f + cachedRows.size() * rowH + Math.max(0, cachedRows.size() - 1) * ROW_GAP;

        if (ctx.editMode() || wasHidden || widthSpring == null || heightSpring == null) {
            widthSpring = new Spring(targetW);
            heightSpring = new Spring(targetH);
            measuredW = targetW;
            measuredH = targetH;
        } else {
            measuredW = widthSpring.approach(targetW);
            measuredH = heightSpring.approach(targetH);
        }
    }

    private List<EffectRow> collectRows(Minecraft mc) {
        if (mc.player == null) {
            peakDurations.clear();
            return List.of();
        }
        Collection<MobEffectInstance> active = mc.player.getActiveEffects();
        if (active.isEmpty()) {
            peakDurations.clear();
            return List.of();
        }

        Set<Holder<MobEffect>> seen = new HashSet<>();
        List<EffectRow> rows = new ArrayList<>(active.size());
        for (MobEffectInstance inst : active) {
            if (!inst.showIcon()) continue;
            Holder<MobEffect> holder = inst.getEffect();
            seen.add(holder);
            MobEffect effect = holder.value();
            String rawName = ChatFormatting.stripFormatting(effect.getDisplayName().getString());
            String baseName = (rawName == null || rawName.isBlank()) ? "Effect" : rawName.trim();
            int amp = inst.getAmplifier();
            String displayName = amp > 0 ? baseName + " " + toRoman(amp + 1) : baseName;

            boolean infinite = inst.isInfiniteDuration();
            int dur = Math.max(0, inst.getDuration());
            float ratio;
            if (infinite) {
                peakDurations.remove(holder);
                ratio = 1f;
            } else {
                int peak = Math.max(dur, peakDurations.getOrDefault(holder, dur));
                peakDurations.put(holder, peak);
                ratio = peak > 0 ? Math.clamp((float) dur / peak, 0f, 1f) : 0f;
            }

            boolean harmful = effect.getCategory() == MobEffectCategory.HARMFUL;
            boolean expiring = !infinite && dur <= EXPIRING_TICKS;
            int colorRgb = 0xFF000000 | (effect.getColor() & 0x00FFFFFF);
            rows.add(new EffectRow(holder, displayName, formatDuration(dur, infinite), dur, ratio, colorRgb, harmful, expiring, infinite));
        }
        peakDurations.keySet().retainAll(seen);

        if (sortByDuration.getValue()) {
            rows.sort((a, b) -> {
                if (a.infinite != b.infinite) return a.infinite ? 1 : -1;
                int cmp = Integer.compare(a.durationTicks, b.durationTicks);
                return cmp != 0 ? cmp : a.name.compareToIgnoreCase(b.name);
            });
        } else {
            rows.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        }
        return rows;
    }

    private List<EffectRow> previewRows() {
        List<EffectRow> list = new ArrayList<>(2);
        MobEffect speed = MobEffects.SPEED.value();
        MobEffect regen = MobEffects.REGENERATION.value();
        String speedName = stripOrDefault(speed.getDisplayName().getString(), "Speed") + " II";
        String regenName = stripOrDefault(regen.getDisplayName().getString(), "Regeneration");
        list.add(new EffectRow(MobEffects.SPEED, speedName, "1:45", 2100, 0.68f,
                0xFF000000 | (speed.getColor() & 0x00FFFFFF), false, false, false));
        list.add(new EffectRow(MobEffects.REGENERATION, regenName, "0:32", 640, 0.42f,
                0xFF000000 | (regen.getColor() & 0x00FFFFFF), false, false, false));
        return list;
    }

    @Override
    public float measuredWidth() {
        return measuredW;
    }

    @Override
    public float measuredHeight() {
        return measuredH;
    }

    @Override
    public void layout(HudContext ctx, float x, float y, float width, float height) {
        if (!enabled || measuredW <= 0f || measuredH <= 0f) {
            bounds = Rect.EMPTY;
            return;
        }
        bounds = new Rect(x, y, measuredW, measuredH);
    }

    @Override
    public void collectMasks(HudContext ctx, List<OperationRenderState> masks) {
        int alpha = Math.round(255 * progress);
        if (!enabled || alpha <= 1 || bounds.isEmpty()) return;
        float offsetY = (1f - progress) * 4f;
        var mask = RenderUtil.glassMask(ctx.graphics(), bounds.x(), bounds.y() + offsetY,
                bounds.right(), bounds.bottom() + offsetY, GlassStyle.CARD, alpha);
        if (mask != null) masks.add(mask);
    }

    @Override
    public void render(HudContext ctx) {
        int alpha = Math.round(255 * progress);
        if (!enabled || alpha <= 1 || bounds.isEmpty() || cachedRows.isEmpty()) return;

        GuiGraphicsExtractor g = ctx.graphics();
        float offsetY = (1f - progress) * 4f;
        float left = bounds.x();
        float top = bounds.y() + offsetY;
        float right = bounds.right();
        float bottom = bounds.bottom() + offsetY;

        int tint = MathUtil.reAlpha(Colors.HUD, Math.round((Colors.HUD >>> 24) * progress));
        RenderUtil.glass(g, left, top, right, bottom, GlassStyle.CARD, tint);

        boolean icons = showIcon.getValue();
        boolean bars = showBar.getValue();
        float rowH = bars ? ROW_H_WITH_BAR : ROW_H_COMPACT;
        float rowY = top + PAD_Y;
        float innerLeft = left + PAD_X;
        float innerRight = right - PAD_X;
        float pulse = (float) (0.5 + 0.5 * Math.sin(Util.getMillis() / 260.0));
        int dividerCol = MathUtil.reAlpha(Colors.DIVIDER, Math.round((Colors.DIVIDER >>> 24) * 0.55f * progress));

        for (int i = 0; i < cachedRows.size(); i++) {
            EffectRow row = cachedRows.get(i);
            float textLeft = innerLeft;
            Color effectCol = new Color(row.colorRgb, true);

            if (icons) {
                float wellY = rowY + (rowH - ICON_BOX) * 0.5f;
                int wellFill = MathUtil.interpolate(ICON_WELL_BASE, effectCol, 0.22f).getRGB();
                RenderUtil.drawRoundedRect(g, innerLeft, wellY, innerLeft + ICON_BOX, wellY + ICON_BOX, GlassStyle.SMALL,
                        MathUtil.reAlpha(wellFill, Math.round(0x88 * progress)));
                RenderUtil.drawRoundedOutline(g, innerLeft, wellY, innerLeft + ICON_BOX, wellY + ICON_BOX, GlassStyle.SMALL,
                        0.75f, MathUtil.reAlpha(row.colorRgb, Math.round(0x52 * progress)));
                int spriteX = Math.round(innerLeft + (ICON_BOX - ICON_PX) * 0.5f);
                int spriteY = Math.round(wellY + (ICON_BOX - ICON_PX) * 0.5f);
                g.blitSprite(GuiPipeline.TEXTURED, Hud.getMobEffectSprite(row.holder),
                        spriteX, spriteY, ICON_PX, ICON_PX, MathUtil.reAlpha(0xFFFFFFFF, alpha));
                textLeft = innerLeft + ICON_BOX + 7f;
            }

            float timeW = FontRegistry.GEIST_BOLD.width(row.timeText, TIME_SIZE);
            float timeX = innerRight - timeW;
            float nameMaxW = Math.max(16f, timeX - textLeft - 8f);
            String fittedName = MediaHud.fitText(FontRegistry.GEIST_BOLD, row.name, NAME_SIZE, nameMaxW);

            float textY = bars ? rowY + 3f : rowY + (rowH - FontRegistry.GEIST_BOLD.height(fittedName, NAME_SIZE)) * 0.5f;
            FontRegistry.GEIST_BOLD.drawString(g, fittedName, NAME_SIZE, textLeft, textY,
                    MathUtil.reAlpha(Colors.PRIMARY, alpha), true);

            int timeColor;
            if (row.expiring) {
                timeColor = MathUtil.interpolate(EXPIRING_A, EXPIRING_B, pulse).getRGB();
            } else if (row.harmful) {
                timeColor = HARMFUL_COLOR;
            } else {
                timeColor = Colors.SECONDARY;
            }
            float timeY = textY + (FontRegistry.GEIST_BOLD.height(fittedName, NAME_SIZE)
                    - FontRegistry.GEIST_BOLD.height(row.timeText, TIME_SIZE)) * 0.5f;
            FontRegistry.GEIST_BOLD.drawString(g, row.timeText, TIME_SIZE, timeX, timeY,
                    MathUtil.reAlpha(timeColor, alpha), true);

            if (bars) {
                float barTop = rowY + rowH - 3.5f;
                float barBottom = barTop + 1.5f;
                float barW = Math.max(8f, innerRight - textLeft);
                RenderUtil.drawRoundedRect(g, textLeft, barTop, innerRight, barBottom, 0.75f,
                        MathUtil.reAlpha(0x26FFFFFF, Math.round(0x26 * progress)));
                float fillRatio = row.infinite ? 1f : row.ratio;
                if (fillRatio > 0.01f) {
                    float fillRight = textLeft + Math.max(2f, barW * fillRatio);
                    int barCol = row.expiring
                            ? MathUtil.interpolate(EXPIRING_A, EXPIRING_B, pulse).getRGB()
                            : MathUtil.interpolate(effectCol, PRIMARY_COLOR, 0.25f).getRGB();
                    RenderUtil.drawRoundedRect(g, textLeft, barTop, Math.min(innerRight, fillRight), barBottom, 0.75f,
                            MathUtil.reAlpha(barCol, Math.round(0xD0 * progress)));
                }
            }

            if (i < cachedRows.size() - 1) {
                int divY = Math.round(rowY + rowH + ROW_GAP * 0.5f);
                g.fill(Math.round(textLeft), divY, Math.round(innerRight), divY + 1, dividerCol);
            }
            rowY += rowH + ROW_GAP;
        }
    }

    private static String stripOrDefault(String raw, String fallback) {
        String s = ChatFormatting.stripFormatting(raw);
        return (s == null || s.isBlank()) ? fallback : s.trim();
    }

    private static String formatDuration(int ticks, boolean infinite) {
        if (infinite) return "∞";
        int totalSec = Math.max(0, ticks / 20);
        int hours = totalSec / 3600;
        int minutes = (totalSec % 3600) / 60;
        int seconds = totalSec % 60;
        if (hours > 0) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.ROOT, "%d:%02d", minutes, seconds);
    }

    private static String toRoman(int number) {
        if (number <= 0) return "";
        if (number > 20) return Integer.toString(number);
        int[] values = {10, 9, 5, 4, 1};
        String[] numerals = {"X", "IX", "V", "IV", "I"};
        StringBuilder sb = new StringBuilder();
        int n = number;
        for (int i = 0; i < values.length; i++) {
            while (n >= values[i]) {
                sb.append(numerals[i]);
                n -= values[i];
            }
        }
        return sb.toString();
    }
}
