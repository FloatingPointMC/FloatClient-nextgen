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

import io.github.floatingpointmc.client.nextgen.module.argument.Argument;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.SelectionList;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import lombok.extern.log4j.Log4j2;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.File;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Android-XML-inspired serializer and deserializer for the HUD layout tree.
 */
@Log4j2
public final class HudLayoutCodec {
    private static final int FORMAT_VERSION = 1;

    private HudLayoutCodec() {
    }

    public static void write(File file, ScreenLayout root) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            Document doc = factory.newDocumentBuilder().newDocument();
            Element rootEl = doc.createElement("ScreenLayout");
            rootEl.setAttribute("version", Integer.toString(FORMAT_VERSION));
            doc.appendChild(rootEl);

            for (HudNode child : root.children()) {
                rootEl.appendChild(writeNode(doc, child, true));
            }

            TransformerFactory tf = TransformerFactory.newInstance();
            tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            Transformer transformer = tf.newTransformer();
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            transformer.transform(new DOMSource(doc), new StreamResult(file));
        } catch (Exception e) {
            log.error("Failed to save HUD layout XML to {}", file.getAbsolutePath(), e);
        }
    }

    private static Element writeNode(Document doc, HudNode node, boolean includeScreenParams) {
        if (node instanceof HudLayout layout) {
            Element el = doc.createElement(layout.type().xmlTag);
            el.setAttribute("id", layout.id());
            el.setAttribute("enabled", Boolean.toString(layout.isEnabled()));
            el.setAttribute("align", layout.align().xmlValue());
            el.setAttribute("spacing", formatFloat(layout.spacing()));
            el.setAttribute("padding", formatFloat(layout.padding()));
            if (layout instanceof LinearLayout linear) {
                el.setAttribute("orientation", linear.isVertical() ? "vertical" : "horizontal");
            } else if (layout instanceof GridLayout grid) {
                el.setAttribute("columns", Integer.toString(grid.columns()));
            }
            if (includeScreenParams) {
                writeParams(el, layout.layoutParams());
            } else if (layout.layoutParams().weight() > 0f) {
                el.setAttribute("weight", formatFloat(layout.layoutParams().weight()));
            }
            for (HudNode child : layout.children()) {
                el.appendChild(writeNode(doc, child, false));
            }
            return el;
        }
        Element el = doc.createElement("Component");
        el.setAttribute("id", node.id());
        el.setAttribute("enabled", Boolean.toString(node.isEnabled()));
        if (includeScreenParams) {
            writeParams(el, node.layoutParams());
        } else if (node.layoutParams().weight() > 0f) {
            el.setAttribute("weight", formatFloat(node.layoutParams().weight()));
        }
        if (node instanceof DraggableComponent comp) {
            for (Argument<?> arg : comp.arguments()) {
                String value = switch (arg) {
                    case CheckBox cb -> Boolean.toString(cb.getValue());
                    case Slider sl -> Double.toString(sl.getValue());
                    case SelectionList sel -> sel.getValue();
                    default -> null;
                };
                if (value == null) continue;
                Element paramEl = doc.createElement("Param");
                paramEl.setAttribute("name", arg.identity);
                paramEl.setAttribute("value", value);
                el.appendChild(paramEl);
            }
        }
        return el;
    }

    private static void writeParams(Element el, LayoutParams p) {
        el.setAttribute("biasX", formatFloat(p.biasX()));
        el.setAttribute("biasY", formatFloat(p.biasY()));
        el.setAttribute("margin", "%s,%s,%s,%s".formatted(
                formatFloat(p.marginLeft()), formatFloat(p.marginTop()),
                formatFloat(p.marginRight()), formatFloat(p.marginBottom())));
    }

    public static @Nullable ScreenLayout read(File file, Map<String, DraggableComponent> registry) {
        if (!file.exists()) return null;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(file);
            Element rootEl = doc.getDocumentElement();
            if (rootEl == null || !"ScreenLayout".equals(rootEl.getTagName())) {
                return null;
            }
            ScreenLayout root = new ScreenLayout();
            Set<String> seen = new HashSet<>();
            Set<String> usedLayoutIds = new HashSet<>();
            usedLayoutIds.add("screen");
            readChildren(rootEl, root, registry, seen, usedLayoutIds, true);
            return root;
        } catch (Exception e) {
            log.warn("Failed to read HUD layout XML from {}, using defaults", file.getAbsolutePath(), e);
            return null;
        }
    }

    private static void readChildren(Element parentEl, HudLayout parent,
                                     Map<String, DraggableComponent> registry,
                                     Set<String> seenComponents,
                                     Set<String> usedLayoutIds,
                                     boolean isRoot) {
        NodeList nodes = parentEl.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node raw = nodes.item(i);
            if (!(raw instanceof Element el)) continue;
            String tag = el.getTagName();
            switch (tag) {
                case "Component" -> {
                    String id = el.getAttribute("id");
                    DraggableComponent comp = registry.get(id);
                    if (comp == null || !seenComponents.add(id)) continue;
                    comp.setEnabled(parseBool(el.getAttribute("enabled"), comp.isEnabled()));
                    readParams(el, comp.layoutParams(), isRoot);
                    readComponentArgs(el, comp);
                    parent.addChild(comp);
                }
                case "LinearLayout", "FlowLayout", "GridLayout" -> {
                    String rawId = el.getAttribute("id");
                    String id = rawId == null || rawId.isBlank() || usedLayoutIds.contains(rawId)
                            ? "layout_" + (usedLayoutIds.size())
                            : rawId.trim();
                    usedLayoutIds.add(id);
                    HudLayout layout = switch (tag) {
                        case "LinearLayout" -> new LinearLayout(id, !"horizontal".equalsIgnoreCase(el.getAttribute("orientation")));
                        case "FlowLayout" -> new FlowLayout(id);
                        default -> new GridLayout(id);
                    };
                    layout.setEnabled(parseBool(el.getAttribute("enabled"), true));
                    layout.setAlign(HudLayout.CrossAlign.parse(el.getAttribute("align")));
                    layout.setSpacing(parseFloat(el.getAttribute("spacing"), 8f));
                    layout.setPadding(parseFloat(el.getAttribute("padding"), 0f));
                    if (layout instanceof GridLayout grid) {
                        grid.setColumns(parseInt(el.getAttribute("columns"), 2));
                    }
                    readParams(el, layout.layoutParams(), isRoot);
                    readChildren(el, layout, registry, seenComponents, usedLayoutIds, false);
                    parent.addChild(layout);
                }
                default -> {
                }
            }
        }
    }

    private static void readComponentArgs(Element compEl, DraggableComponent comp) {
        if (comp.arguments().isEmpty()) return;
        NodeList children = compEl.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node raw = children.item(i);
            if (!(raw instanceof Element paramEl) || !"Param".equals(paramEl.getTagName())) continue;
            String name = paramEl.getAttribute("name");
            String value = paramEl.getAttribute("value");
            if (name == null || name.isBlank() || value == null) continue;
            for (Argument<?> arg : comp.arguments()) {
                if (!arg.identity.equals(name)) continue;
                switch (arg) {
                    case CheckBox cb -> cb.setValue(Boolean.parseBoolean(value.trim()));
                    case Slider sl -> {
                        try {
                            sl.setValue(Double.parseDouble(value.trim()));
                        } catch (NumberFormatException _) {
                            // Keep default value if malformed.
                        }
                    }
                    case SelectionList sel -> {
                        if (sel.getModes().contains(value)) sel.setValue(value);
                    }
                    default -> {
                    }
                }
                break;
            }
        }
    }

    private static void readParams(Element el, LayoutParams p, boolean readScreenParams) {
        if (readScreenParams) {
            p.setBiasX(parseFloat(el.getAttribute("biasX"), p.biasX()));
            p.setBiasY(parseFloat(el.getAttribute("biasY"), p.biasY()));
            String marginAttr = el.getAttribute("margin");
            if (marginAttr != null && !marginAttr.isBlank()) {
                String[] parts = marginAttr.split(",");
                if (parts.length == 4) {
                    p.margin(parseFloat(parts[0], 6f), parseFloat(parts[1], 6f),
                            parseFloat(parts[2], 6f), parseFloat(parts[3], 6f));
                }
            }
        }
        String weightAttr = el.getAttribute("weight");
        if (weightAttr != null && !weightAttr.isBlank()) {
            p.setWeight(parseFloat(weightAttr, 0f));
        }
    }

    private static String formatFloat(float v) {
        if (Math.abs(v - Math.round(v)) < 0.001f) {
            return Integer.toString(Math.round(v));
        }
        return String.format(Locale.ROOT, "%.3f", v);
    }

    private static float parseFloat(@Nullable String s, float fallback) {
        if (s == null || s.isBlank()) return fallback;
        try {
            float v = Float.parseFloat(s.trim());
            return Float.isFinite(v) ? v : fallback;
        } catch (NumberFormatException _) {
            return fallback;
        }
    }

    private static int parseInt(@Nullable String s, int fallback) {
        if (s == null || s.isBlank()) return fallback;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException _) {
            return fallback;
        }
    }

    private static boolean parseBool(@Nullable String s, boolean fallback) {
        if (s == null || s.isBlank()) return fallback;
        return Boolean.parseBoolean(s.trim());
    }
}
