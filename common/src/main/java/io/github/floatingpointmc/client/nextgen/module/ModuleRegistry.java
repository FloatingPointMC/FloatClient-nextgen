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

package io.github.floatingpointmc.client.nextgen.module;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import io.github.floatingpointmc.client.nextgen.config.ConfigManager;
import io.github.floatingpointmc.client.nextgen.event.impl.client.KeyEvent;
import io.github.floatingpointmc.client.nextgen.event.impl.client.TickEvent;
import io.github.floatingpointmc.client.nextgen.extension.ExtensionRegistry;
import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.*;
import io.github.floatingpointmc.client.nextgen.module.impl.combat.*;
import io.github.floatingpointmc.client.nextgen.module.impl.misc.*;
import io.github.floatingpointmc.client.nextgen.module.impl.movement.*;
import io.github.floatingpointmc.client.nextgen.module.impl.player.*;
import io.github.floatingpointmc.client.nextgen.module.impl.render.*;
import io.github.floatingpointmc.client.nextgen.module.impl.world.*;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import io.github.vlouboos.standaloneevent.api.StandaloneEventAPI;
import it.unimi.dsi.fastutil.objects.*;
import lombok.extern.log4j.Log4j2;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Log4j2
public class ModuleRegistry {
    private static final @NotNull Object2ReferenceMap<String, Module> modules;
    private static final @NotNull Object2ReferenceMap<Category, ReferenceSet<Module>> modulesByCategory;
    private static final ArrayDeque<Module> enabledModules = new ArrayDeque<>();
    private static boolean loaded;

    static {
        var implementations = new Object2ReferenceLinkedOpenHashMap<String, Module>();
        var implementationsByCategory = new Object2ReferenceLinkedOpenHashMap<Category, ReferenceSet<Module>>();
        var combatImplementations = new ReferenceLinkedOpenHashSet<Module>();
        var movementImplementations = new ReferenceLinkedOpenHashSet<Module>();
        var renderImplementations = new ReferenceLinkedOpenHashSet<Module>();
        var playerImplementations = new ReferenceLinkedOpenHashSet<Module>();
        var worldImplementations = new ReferenceLinkedOpenHashSet<Module>();
        var miscImplementations = new ReferenceLinkedOpenHashSet<Module>();
        add(implementations, combatImplementations,
                new AntiBot(),
                new AutoHeal(),
                new Criticals(),
                new KillAura(),
                new TPAura(),
                new Velocity()
        );
        add(implementations, movementImplementations,
                new AntiVoid(),
                new Blink(),
                new Fly(),
                new InvMove(),
                new KeepSprint(),
//                new LiquidWalk(), TODO: Bypass
                new NoSlow(),
                new Phase(),
                new Speed(),
                new Sprint(),
                new Step(),
                new StrafeFix(),
                new TargetStrafe()
        );
        add(implementations, renderImplementations,
                new Animation(),
                new ClickGUI(),
                new ESP(),
                new FullBright(),
                new HUD(),
                new NameTags(),
                new NoHurtCam(),
                new Notification(),
                new Rotation(),
                new Tracer(),
                new ViewClip(),
                new XRay()
        );
        add(implementations, playerImplementations,
                new AutoTool(),
                new FastEat(),
                new InvManager(),
                new NoFall(),
                new NoRotate(),
                new Regen()
        );
        add(implementations, worldImplementations,
                new BuildFireRocket(),
//                new ChestAura(), TODO: Byass
                new ChestStealer(),
                new FastBreak(),
                new Scaffold(),
                new Timer()
        );
        add(implementations, miscImplementations,
                new AutoPlay(),
                new Disabler(),
                new InvFilter(),
                new PingSpoof(),
                new Target(),
                new Team()
        );
        ExtensionRegistry.all().forEach(e -> {
            List<Module> moduleList = e.readAndLock();
            for (Module module : moduleList) {
                switch (module.getCategory()) {
                    case COMBAT -> add(implementations, combatImplementations, module);
                    case MOVEMENT -> add(implementations, movementImplementations, module);
                    case RENDER -> add(implementations, renderImplementations, module);
                    case PLAYER -> add(implementations, playerImplementations, module);
                    case WORLD -> add(implementations, worldImplementations, module);
                    case MISC -> add(implementations, miscImplementations, module);
                }
            }
        });
        implementationsByCategory.put(Category.COMBAT, ReferenceSets.unmodifiable(combatImplementations));
        implementationsByCategory.put(Category.MOVEMENT, ReferenceSets.unmodifiable(movementImplementations));
        implementationsByCategory.put(Category.RENDER, ReferenceSets.unmodifiable(renderImplementations));
        implementationsByCategory.put(Category.PLAYER, ReferenceSets.unmodifiable(playerImplementations));
        implementationsByCategory.put(Category.WORLD, ReferenceSets.unmodifiable(worldImplementations));
        implementationsByCategory.put(Category.MISC, ReferenceSets.unmodifiable(miscImplementations));

        modulesByCategory = Object2ReferenceMaps.unmodifiable(implementationsByCategory);
        modules = Object2ReferenceMaps.unmodifiable(implementations);
        StandaloneEventAPI.getApi().register(ModuleRegistry.class);
    }

    private static void migrateHudSettings(JsonObject json) {
        if (!json.has("modulelist") && !json.has("sessioninfo")) return;
        JsonObject hud = json.get("hud") instanceof JsonObject existing ? existing : new JsonObject();
        JsonObject settings = hud.get("arguments") instanceof JsonObject args ? args : new JsonObject();
        for (String id : List.of("modulelist", "sessioninfo")) {
            if (!(json.get(id) instanceof JsonObject old)) continue;
            if (!settings.has(id) && old.has("enabled")) settings.add(id, old.get("enabled"));
            if (id.equals("modulelist") && old.get("arguments") instanceof JsonObject options
                    && !settings.has("norendermodule") && options.has("norendermodule")) {
                settings.add("norendermodule", options.get("norendermodule"));
            }
        }
        hud.add("arguments", settings);
        json.add("hud", hud);
    }

    public static void init() {
        JsonObject json = ConfigManager.readConfig("module");
        migrateHudSettings(json);
        if (!json.has("invfilter") && json.get("invmanager") instanceof JsonObject manager
                && manager.get("arguments") instanceof JsonObject arguments && arguments.has("maxblocks")) {
            JsonObject filter = new JsonObject();
            JsonObject filterArguments = new JsonObject();
            filterArguments.add("maxblocks", arguments.get("maxblocks"));
            filter.add("arguments", filterArguments);
            json.add("invfilter", filter);
        }
        for (Module module : modules.values()) {
            if (json.has(module.getIdentity())) {
                JsonElement moduleElement = json.getAsJsonObject(module.getIdentity());
                if (moduleElement.isJsonObject()) {
                    JsonObject moduleJson = moduleElement.getAsJsonObject();
                    if (moduleJson.has("enabled") && moduleJson.get("enabled").isJsonPrimitive()) {
                        if (moduleJson.get("enabled").getAsBoolean()) enabledModules.add(module);
                        else enabledModules.remove(module);
                    }
                    if (moduleJson.has("key") && moduleJson.get("key").isJsonPrimitive() && moduleJson.get("key").getAsJsonPrimitive().isNumber()) {
                        module.setKey(moduleJson.get("key").getAsInt());
                    }
                    if (moduleJson.has("arguments") && moduleJson.get("arguments").isJsonObject()) {
                        JsonObject argumentsJson = moduleJson.getAsJsonObject("arguments");
                        for (Argument<?> argument : module.getArguments()) {
                            if (argumentsJson.has(argument.identity)) {
                                JsonElement argumentJson = argumentsJson.get(argument.identity);
                                switch (argument) {
                                    case CheckBox checkBox when argumentJson.isJsonPrimitive() && argumentJson.getAsJsonPrimitive().isBoolean() ->
                                            checkBox.setValue(argumentJson.getAsBoolean());
                                    case Slider slider when argumentJson.isJsonPrimitive() && argumentJson.getAsJsonPrimitive().isNumber() ->
                                            slider.setValue(argumentJson.getAsDouble());
                                    case SelectionList selectionList when argumentJson.isJsonPrimitive() && argumentJson.getAsJsonPrimitive().isString() ->
                                            selectionList.setValue(argumentJson.getAsString());
                                    case RangeSlider rangeSlider when argumentJson.isJsonArray() -> {
                                        JsonArray sliderArray = argumentJson.getAsJsonArray();
                                        if (sliderArray.size() == 2 && sliderArray.get(0).isJsonPrimitive() && sliderArray.get(1).isJsonPrimitive()) {
                                            JsonPrimitive left = sliderArray.get(0).getAsJsonPrimitive(), right = sliderArray.get(1).getAsJsonPrimitive();
                                            if (left.isNumber() && right.isNumber()) {
                                                double l = left.getAsDouble(), r = right.getAsDouble();
                                                if (r - l >= -1e-4) rangeSlider.setValues(l, r);
                                            }
                                        }
                                    }
                                    case ReorderableList<?> reorderableList when argumentJson.isJsonArray() -> {
                                        JsonArray reorderableArray = argumentJson.getAsJsonArray();
                                        applyJsonToReorderableList(reorderableList, reorderableArray);
                                    }
                                    default -> {
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        log.info("Loaded {} modules.", modules.size());
    }

    private static <T> void applyJsonToReorderableList(ReorderableList<T> list, JsonArray array) {
        List<ReorderableList.Element<T>> elements = new ArrayList<>(array.size());
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject elementJson = element.getAsJsonObject();
            if (elementJson.has("raw") && elementJson.has("enabled")) {
                ReorderableList.Element<T> e = ReorderableList.Element.newElement(list.getElementClass());
                if (elementJson.get("raw").isJsonPrimitive()) {
                    e.setValue(elementJson.get("raw").getAsString());
                }
                if (elementJson.get("enabled").isJsonPrimitive()) {
                    e.setEnabled(elementJson.get("enabled").getAsBoolean());
                }
                elements.add(e);
            }
        }
        if (!list.isResizable() && elements.size() != list.getValue().size()) return;
        list.setValue(elements);
    }

    public static void shutdown() {
        if (!loaded) return;
        JsonObject json = new JsonObject();
        for (Module module : modules.values()) {
            JsonObject moduleJson = new JsonObject();
            moduleJson.addProperty("enabled", module.isEnabled());
            moduleJson.addProperty("key", module.getKey());
            if (!module.getArguments().isEmpty()) {
                JsonObject argumentsJson = createArgumentsJson(module);
                moduleJson.add("arguments", argumentsJson);
            }
            json.add(module.getIdentity(), moduleJson);
        }
        ConfigManager.writeConfig("module", json);
    }

    private static @NonNull JsonObject createArgumentsJson(Module module) {
        JsonObject argumentsJson = new JsonObject();
        for (Argument<?> argument : module.getArguments()) {
            switch (argument) {
                case CheckBox checkBox -> argumentsJson.addProperty(checkBox.identity, checkBox.getConfiguredValue());
                case Slider slider -> argumentsJson.addProperty(slider.identity, slider.getValue());
                case SelectionList selectionList ->
                        argumentsJson.addProperty(selectionList.identity, selectionList.getValue());
                case RangeSlider rangeSlider -> {
                    JsonArray sliderArray = new JsonArray();
                    sliderArray.add(rangeSlider.getMinValue());
                    sliderArray.add(rangeSlider.getMaxValue());
                    argumentsJson.add(rangeSlider.identity, sliderArray);
                }
                case ReorderableList<?> reorderableList -> {
                    JsonArray reorderableListArray = new JsonArray();
                    for (ReorderableList.Element<?> element : reorderableList.getValue()) {
                        JsonObject elementJson = new JsonObject();
                        elementJson.addProperty("raw", element.getRaw());
                        elementJson.addProperty("enabled", element.isEnabled());
                        reorderableListArray.add(elementJson);
                    }
                    argumentsJson.add(reorderableList.identity, reorderableListArray);
                }
                default -> {
                }
            }
        }
        return argumentsJson;
    }

    private static void add(@NotNull Object2ReferenceLinkedOpenHashMap<String, Module> implementations, @NotNull ReferenceLinkedOpenHashSet<Module> implementationsInCategory, @NotNull Module @NotNull ... modules) {
        for (Module module : modules) {
            if (implementations.containsKey(module.getIdentity())) {
                throw new IllegalArgumentException("Module with id " + module.getIdentity() + " already exists");
            }
            implementations.put(module.getIdentity(), module);
            implementationsInCategory.add(module);
        }
    }

    public static @NotNull ReferenceSet<Module> getByCategory(@NotNull Category category) {
        return modulesByCategory.get(category);
    }

    public static @NotNull Optional<Module> get(@NotNull String identity) {
        return Optional.ofNullable(modules.get(identity));
    }

    @EventHandler
    public static void onKey(@NotNull KeyEvent e) {
        for (Module module : modules.values()) {
            if (module.getKey() == e.key) module.toggle();
        }
    }

    @EventHandler
    public static void onTick(@NotNull TickEvent e) {
        if (Minecraft.getInstance().player == null) return;
        if (!loaded) {
            while (!enabledModules.isEmpty()) {
                enabledModules.poll().setEnabled(true, false);
            }
            loaded = true;
        }
    }

    public static void enable(@NotNull Module module) {
        enabledModules.add(module);
    }

    public static ReferenceCollection<Module> all() {
        return ReferenceCollections.unmodifiable(modules.values());
    }
}
