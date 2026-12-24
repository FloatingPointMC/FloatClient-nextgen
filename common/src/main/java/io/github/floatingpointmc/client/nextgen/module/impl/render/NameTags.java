package io.github.floatingpointmc.client.nextgen.module.impl.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import io.github.floatingpointmc.client.nextgen.event.impl.render.Render3DEvent;
import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Category;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.ModuleRegistry;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.CheckBox;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;
import io.github.floatingpointmc.client.nextgen.module.impl.combat.AntiBot;
import io.github.floatingpointmc.client.nextgen.module.impl.misc.Team;
import io.github.floatingpointmc.client.nextgen.ui.font.FontRegistry;
import io.github.floatingpointmc.client.nextgen.ui.font.GuiTextLayout;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.OperationRenderState;
import io.github.floatingpointmc.client.nextgen.ui.shader.state.impl.TextRenderState;
import io.github.floatingpointmc.client.nextgen.util.render.BlurUtil;
import io.github.floatingpointmc.client.nextgen.util.render.RenderUtil;
import io.github.vlouboos.standaloneevent.api.EventHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class NameTags extends Module {
    private static final float NAME_SIZE = 3.5f;
    private static final float DISTANCE_SIZE = 3f;
    private static final float HEIGHT = 20f;
    private static boolean enabled;
    private static final GuiRenderState tagState = new GuiRenderState();
    private static GuiRenderer tagRenderer;
    private static final DecimalFormat distanceFormat = new DecimalFormat("0.##");

    private final Slider normalDistance = new Slider("normaldistance", 5, 3, 20, 0.1);
    private final Slider backgroundAlpha = new Slider("backgroundalpha", 190, 1, 255, 1);
    private final CheckBox blur = new CheckBox("blur", true);
    private final CheckBox bloom = new CheckBox("bloom", true);
    private final Slider bloomValue = new Slider("bloomvalue", 2, bloom::getValue, 1, 5, 1);

    public NameTags() {
        super("nametags", Category.RENDER);
        addArguments(normalDistance, backgroundAlpha, blur, bloom, bloomValue);
    }

    @Override
    protected void onEnable() {
        enabled = true;
    }

    @Override
    protected void onDisable() {
        enabled = false;
    }

    public static boolean replacesVanillaName(Player player) {
        return enabled && tagName(player) != null;
    }

    private static @Nullable Component tagName(Player player) {
        if (mc.player == null || !player.isAlive() || player.isInvisible()) return null;
        if (player == mc.player && mc.options.getCameraType().isFirstPerson()) return null;
        Component displayName = player.getDisplayName();
        String name = ChatFormatting.stripFormatting(displayName.getString());
        return name.isBlank() || name.contains("[NPC") ? null : displayName;
    }

    @EventHandler
    public void onRender3D(Render3DEvent event) {
        if (mc.player == null || mc.level == null) return;
        AntiBot antiBot = (AntiBot) ModuleRegistry.get("antibot").orElseThrow();
        GuiGraphicsExtractor graphics = new GuiGraphicsExtractor(mc, tagState, 0, 0);
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var camera = mc.gameRenderer.mainCamera();
        Matrix4f projection = camera.getViewRotationProjectionMatrix(new Matrix4f());
        Vector4f projected = new Vector4f();
        float fullSizeRange = normalDistance.getValue().floatValue() * 10f;
        List<Tag> tags = new ArrayList<>();
        List<OperationRenderState> lenses = new ArrayList<>();
        List<OperationRenderState> shadows = new ArrayList<>();

        for (Player player : mc.level.players()) {
            Component displayName = tagName(player);
            if (displayName == null) continue;
            Vec3 offset = player.getPosition(partialTick).subtract(camera.position());
            projection.transform((float) offset.x, (float) offset.y + player.getBbHeight(), (float) offset.z, 1f, projected);
            if (projected.w <= 0f || !projected.isFinite()) continue;
            float center = (1f + projected.x / projected.w) * graphics.guiWidth() * 0.5f;
            float bottom = (1f - projected.y / projected.w) * graphics.guiHeight() * 0.5f;
            float distance = mc.player.distanceTo(player);
            float scale = fullSizeRange / Math.max(distance, fullSizeRange);
            float top = bottom - (HEIGHT + 2f) * scale;
            if (top >= graphics.guiHeight() || bottom <= 0f) continue;

            String team = Team.isOnSameTeam(player) ? LanguageManager.get("module.nametags.team") : "";
            String bot = player != mc.player && antiBot.isEnabled() && antiBot.isBot(player) ? LanguageManager.get("module.nametags.bot") : "";
            String meters = LanguageManager.get("module.nametags.distance").formatted(distanceFormat.format(distance));
            GuiTextLayout name = FontRegistry.GEIST_BOLD.layout(displayName, NAME_SIZE);
            float nameWidth = name.width() + prefixWidth(team) + prefixWidth(bot);
            float width = 10f + Math.max(50f, Math.max(nameWidth, FontRegistry.GEIST.width(meters, DISTANCE_SIZE)));
            float left = center - width * scale * 0.5f;
            if (left >= graphics.guiWidth() || left + width * scale <= 0f) continue;
            float health = Math.clamp(player.getHealth() / Math.max(1f, player.getMaxHealth()), 0f, 1f);
            tags.add(new Tag(left, top, width, scale, distance, health, name, team, bot, meters));
            if (scale < 0.25f) continue;
            float right = left + width * scale, lower = top + HEIGHT * scale;
            if (blur.getValue()) {
                var lens = RenderUtil.glassMask(graphics, left, top, right, lower, 7f * scale, 255);
                if (lens != null) lenses.add(lens);
            }
            if (bloom.getValue()) {
                // Bloom uses actual color, not the normals encoded in a lens mask.
                var shadow = RenderUtil.roundedRect(graphics, left, top, right, lower, 7f * scale, 0xFF000000);
                if (shadow != null) shadows.add(shadow);
            }
        }

        if (tags.isEmpty()) return;
        if (!lenses.isEmpty()) BlurUtil.liquidGlass(graphics, 14f, 0.04f, lenses.toArray(OperationRenderState[]::new));
        if (!shadows.isEmpty()) {
            BlurUtil.bloomKawase(graphics, bloomValue.getValue().intValue(), 2, shadows.toArray(OperationRenderState[]::new));
        }
        tags.sort(Comparator.comparingDouble(Tag::distance).reversed());
        int bgAlpha = backgroundAlpha.getValue().intValue();
        int effectiveAlpha = blur.getValue() ? Math.round(bgAlpha * 0.45f) : bgAlpha;
        int background = (effectiveAlpha << 24) | 0x12141C;
        for (Tag tag : tags) tag.draw(graphics, background);

        // Flush only the tags here, leaving the extracted HUD for its own pass.
        if (tagRenderer == null) {
            tagRenderer = new GuiRenderer(tagState, mc.gameRenderer.featureRenderDispatcher(), List.of());
        }
        var projectionBuffer = RenderSystem.getProjectionMatrixBuffer();
        var projectionType = RenderSystem.getProjectionType();
        try {
            GpuTexture depthTexture = mc.gameRenderer.mainRenderTarget().getDepthTexture();
            assert depthTexture != null;
            RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(depthTexture, 0.0);
            tagRenderer.render();
            tagRenderer.endFrame();
        } finally {
            assert projectionBuffer != null;
            RenderSystem.setProjectionMatrix(projectionBuffer, projectionType);
        }
    }

    private static float prefixWidth(String prefix) {
        return prefix.isEmpty() ? 0f : FontRegistry.GEIST_BOLD.width(prefix, NAME_SIZE) + 2f;
    }

    private record Tag(float left, float top, float width, float scale, float distance, float health,
                       GuiTextLayout name, String team, String bot, String meters) {
        void draw(GuiGraphicsExtractor graphics, int background) {
            var pose = graphics.pose();
            pose.pushMatrix();
            try {
                pose.translate(left, top).scale(scale);
                RenderUtil.glass(graphics, 0, 0, width, HEIGHT, 7, background);
                float halfBar = (width - 12f) * health * 0.5f;
                RenderUtil.drawRoundedRect(graphics, width * 0.5f - halfBar, HEIGHT - 2f,
                        width * 0.5f + halfBar, HEIGHT - 0.5f, 0.75f, 0xFFD4ACFF);
                float textX = 5f;
                if (!team.isEmpty()) {
                    FontRegistry.GEIST_BOLD.drawString(graphics, team, NAME_SIZE, textX, 1, 0xFF55FF55, true);
                    textX += prefixWidth(team);
                }
                if (!bot.isEmpty()) {
                    FontRegistry.GEIST_BOLD.drawString(graphics, bot, NAME_SIZE, textX, 1, 0xFFFFFF55, true);
                    textX += prefixWidth(bot);
                }
                new TextRenderState(graphics, name, textX, 1, 0xFFFFFFFF, true).submit(graphics);
                FontRegistry.GEIST.drawString(graphics, meters, DISTANCE_SIZE, 5, 10, 0xFFFFFFFF, true);
            } finally {
                pose.popMatrix();
            }
        }
    }
}
