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

package io.github.floatingpointmc.client.nextgen.module.impl.render.hud.layout;

import io.github.floatingpointmc.client.nextgen.config.ConfigManager;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.*;

public final class HudLayoutManager {
    private static final String FILE_NAME = "hud_layout.xml";

    private final Map<String, DraggableComponent> components = new LinkedHashMap<>();
    private final Map<String, LayoutParams> defaultParams = new HashMap<>();
    private final Map<String, Boolean> defaultEnabled = new HashMap<>();
    private ScreenLayout root = new ScreenLayout();
    private int layoutCounter = 1;

    public void register(DraggableComponent component, LayoutParams defaults, boolean enabledByDefault) {
        components.put(component.id(), component);
        defaultParams.put(component.id(), defaults.copy());
        defaultEnabled.put(component.id(), enabledByDefault);
        component.layoutParams().copyFrom(defaults);
        component.setEnabled(enabledByDefault);
    }

    public ScreenLayout root() {
        return root;
    }

    public Collection<DraggableComponent> components() {
        return Collections.unmodifiableCollection(components.values());
    }

    public @Nullable DraggableComponent component(String id) {
        return components.get(id);
    }

    public boolean isEnabled(String id) {
        DraggableComponent comp = components.get(id);
        return comp != null && comp.isEnabled();
    }

    public void setEnabled(String id, boolean enabled) {
        DraggableComponent comp = components.get(id);
        if (comp != null) {
            comp.setEnabled(enabled);
        }
    }

    private File layoutFile() {
        return new File(ConfigManager.directory(), FILE_NAME);
    }

    public void loadOrDefault() {
        ScreenLayout loaded = HudLayoutCodec.read(layoutFile(), components);
        if (loaded == null) {
            resetToDefault();
            return;
        }
        root = loaded;
        reconcileMissingComponents();
        syncCounter(root);
    }

    public void save() {
        HudLayoutCodec.write(layoutFile(), root);
    }

    public void resetToDefault() {
        for (DraggableComponent comp : components.values()) {
            if (comp.parent() != null) {
                comp.parent().removeChild(comp);
            }
            LayoutParams def = defaultParams.get(comp.id());
            if (def != null) comp.layoutParams().copyFrom(def);
            comp.setEnabled(defaultEnabled.getOrDefault(comp.id(), true));
        }

        ScreenLayout fresh = new ScreenLayout();
        LinearLayout topLeft = new LinearLayout("top_left_stack", true);
        topLeft.setSpacing(8f);
        topLeft.setPadding(0f);
        topLeft.setAlign(HudLayout.CrossAlign.START);
        topLeft.layoutParams().bias(0f, 0f).margin(6f, 6f, 6f, 6f);
        addIfPresent(topLeft, "watermark");
        addIfPresent(topLeft, "session_info");
        addIfPresent(topLeft, "media");
        fresh.addChild(topLeft);

        addIfPresent(fresh, "player_info");
        addIfPresent(fresh, "module_list");
        addIfPresent(fresh, "scoreboard");
        addIfPresent(fresh, "potion_info");
        addIfPresent(fresh, "target_info");

        root = fresh;
        layoutCounter = 1;
        save();
    }

    private void addIfPresent(HudLayout parent, String id) {
        DraggableComponent comp = components.get(id);
        if (comp != null) {
            parent.addChild(comp);
        }
    }

    private void reconcileMissingComponents() {
        Set<String> present = new HashSet<>();
        collectComponentIds(root, present);
        for (DraggableComponent comp : components.values()) {
            if (!present.contains(comp.id())) {
                LayoutParams def = defaultParams.get(comp.id());
                if (def != null) comp.layoutParams().copyFrom(def);
                comp.setEnabled(defaultEnabled.getOrDefault(comp.id(), false));
                root.addChild(comp);
            }
        }
    }

    private void collectComponentIds(HudLayout layout, Set<String> out) {
        for (HudNode child : layout.children()) {
            if (child instanceof HudLayout sub) {
                collectComponentIds(sub, out);
            } else {
                out.add(child.id());
            }
        }
    }

    private void syncCounter(HudLayout layout) {
        for (HudNode child : layout.children()) {
            if (child instanceof HudLayout sub) {
                if (sub.id().startsWith("layout_")) {
                    try {
                        layoutCounter = Math.max(layoutCounter, Integer.parseInt(sub.id().substring(7)) + 1);
                    } catch (NumberFormatException _) {
                        // Ignore custom id suffix.
                    }
                }
                syncCounter(sub);
            }
        }
    }

    public HudLayout createLayout(HudLayout.LayoutType type, @Nullable HudLayout parent) {
        HudLayout targetParent = parent != null ? parent : root;
        String id = "layout_" + (layoutCounter++);
        HudLayout created = instantiate(type, id);
        created.setSpacing(8f);
        created.setPadding(6f);
        created.layoutParams().bias(0.5f, 0.5f).margin(6f, 6f, 6f, 6f);
        targetParent.addChild(created);
        return created;
    }

    public void deleteLayout(HudLayout layout) {
        if (layout.isScreen() || layout.parent() == null) return;
        HudLayout parent = layout.parent();
        int idx = parent.children().indexOf(layout);
        List<HudNode> moving = new ArrayList<>(layout.children());
        layout.clearChildren();
        for (int i = 0; i < moving.size(); i++) {
            HudNode child = moving.get(i);
            if (parent.isScreen()) {
                Rect screenRect = layout.screenBoundsOf(child);
                child.layoutParams().margin(6f, 6f, 6f, 6f);
                root.addChild(child);
                root.updateBiasFromPosition(child, screenRect.x(), screenRect.y());
            } else {
                parent.addChild(Math.max(0, idx + i), child);
            }
        }
        parent.removeChild(layout);
    }

    public HudLayout changeLayoutType(HudLayout old, HudLayout.LayoutType newType) {
        if (old.isScreen() || old.parent() == null || old.type() == newType) return old;
        HudLayout parent = old.parent();
        int idx = parent.children().indexOf(old);
        HudLayout replacement = instantiate(newType, old.id());
        replacement.setEnabled(old.isEnabled());
        replacement.setAlign(old.align());
        replacement.setSpacing(old.spacing());
        replacement.setPadding(old.padding());
        replacement.setColumns(old.columns());
        replacement.layoutParams().copyFrom(old.layoutParams());

        List<HudNode> children = new ArrayList<>(old.children());
        old.clearChildren();
        for (HudNode child : children) {
            replacement.addChild(child);
        }
        parent.removeChild(old);
        parent.addChild(Math.max(0, idx), replacement);
        return replacement;
    }

    public void reparent(HudNode node, HudLayout targetParent, int index) {
        if (node == targetParent) return;
        if (node instanceof HudLayout layout && (layout.isScreen() || layout.isAncestorOf(targetParent))) return;
        targetParent.addChild(index, node);
    }

    private static HudLayout instantiate(HudLayout.LayoutType type, String id) {
        return switch (type) {
            case LINEAR_HORIZONTAL -> new LinearLayout(id, false);
            case FLOW -> new FlowLayout(id);
            case GRID -> new GridLayout(id);
            default -> new LinearLayout(id, true);
        };
    }

    public void collectLayouts(List<HudLayout> out) {
        collectLayoutsRecursive(root, out);
    }

    private void collectLayoutsRecursive(HudLayout layout, List<HudLayout> out) {
        for (HudNode child : layout.children()) {
            if (child instanceof HudLayout sub) {
                out.add(sub);
                collectLayoutsRecursive(sub, out);
            }
        }
    }

    public @Nullable HudNode hitTest(double screenX, double screenY, boolean editMode) {
        return hitTestRecursive(root, screenX, screenY, editMode);
    }

    private @Nullable HudNode hitTestRecursive(HudLayout layout, double screenX, double screenY, boolean editMode) {
        double[] local = layout.toLocalPoint(screenX, screenY);
        List<HudNode> children = layout.children();
        for (int i = children.size() - 1; i >= 0; i--) {
            HudNode child = children.get(i);
            if (!(editMode ? child.isEnabled() : !child.bounds().isEmpty())) continue;
            if (child instanceof HudLayout sub) {
                HudNode nested = hitTestRecursive(sub, screenX, screenY, editMode);
                if (nested != null) return nested;
                if (sub.bounds().contains(local[0], local[1])) return sub;
            } else if (child.bounds().contains(local[0], local[1])) {
                return child;
            }
        }
        return null;
    }

    public @Nullable HudLayout findDropTarget(@Nullable HudNode dragged, double screenX, double screenY) {
        return findDropTargetRecursive(root, dragged, screenX, screenY);
    }

    private @Nullable HudLayout findDropTargetRecursive(HudLayout layout, @Nullable HudNode dragged,
                                                        double screenX, double screenY) {
        double[] local = layout.toLocalPoint(screenX, screenY);
        List<HudNode> children = layout.children();
        for (int i = children.size() - 1; i >= 0; i--) {
            HudNode child = children.get(i);
            if (!(child instanceof HudLayout sub) || !sub.isEnabled()) continue;
            if (sub == dragged || (dragged instanceof HudLayout dl && dl.isAncestorOf(sub))) continue;
            HudLayout deeper = findDropTargetRecursive(sub, dragged, screenX, screenY);
            if (deeper != null) return deeper;
            if (sub.bounds().expanded(4f).contains(local[0], local[1])) return sub;
        }
        return null;
    }

    public void layout(HudContext ctx) {
        root.measure(ctx, ctx.screenWidth(), ctx.screenHeight());
        root.layout(ctx, 0f, 0f, ctx.screenWidth(), ctx.screenHeight());
    }

    public void collectMasks(HudContext ctx, List<OperationRenderState> masks) {
        root.collectMasks(ctx, masks);
    }

    public void render(HudContext ctx) {
        root.render(ctx);
    }

    public boolean mouseClicked(HudContext ctx, double mouseX, double mouseY, int button) {
        return root.mouseClicked(ctx, mouseX, mouseY, button);
    }

    public void tick(Minecraft mc) {
        for (DraggableComponent comp : components.values()) {
            comp.tick(mc);
        }
    }

    public void onPlayerTicked() {
        for (DraggableComponent comp : components.values()) {
            comp.onPlayerTicked();
        }
    }

    public void resetComponents() {
        for (DraggableComponent comp : components.values()) {
            comp.reset();
        }
    }
}
