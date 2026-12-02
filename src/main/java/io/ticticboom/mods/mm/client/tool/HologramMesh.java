package io.ticticboom.mods.mm.client.tool;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.ticticboom.mods.mm.builder.AssemblyPlanner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The placement ghosts, baked once into GPU buffers (one per block layer) and drawn see-through every frame. The
 * geometry comes from {@link ModelBlockRenderer#tesselateBlock} over a {@link HologramLevel}. Faces between ghosts are
 * culled the way the world culls them, connected textures join up and each side keeps its shading. Vertices are stored
 * relative to {@link #origin}, so they stay precise far from 0,0. Rebuild only when the ghosts change; never per frame.
 */
final class HologramMesh {
    private static final RenderType[] LAYERS = {
            RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout(), RenderType.translucent()
    };

    private final Map<RenderType, VertexBuffer> buffers = new HashMap<>();
    private final HologramLevel level = new HologramLevel();
    private BlockPos origin = BlockPos.ZERO;

    void rebuild(List<AssemblyPlanner.Planned> ghosts) {
        close();
        if (ghosts.isEmpty()) {
            return;
        }
        level.clear();
        for (AssemblyPlanner.Planned ghost : ghosts) {
            level.put(ghost.pos(), ghost.state(), null);
        }
        origin = ghosts.get(0).pos();

        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        ModelBlockRenderer renderer = dispatcher.getModelRenderer();
        RandomSource random = RandomSource.create();
        PoseStack poseStack = new PoseStack();
        Map<RenderType, BufferBuilder> builders = new HashMap<>();
        for (RenderType layer : LAYERS) {
            BufferBuilder builder = new BufferBuilder(layer.bufferSize());
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            builders.put(layer, builder);
        }

        for (AssemblyPlanner.Planned ghost : ghosts) {
            BlockState state = ghost.state();
            if (state.getRenderShape() != RenderShape.MODEL) continue;
            BlockPos pos = ghost.pos();
            var model = dispatcher.getBlockModel(state);
            long seed = state.getSeed(pos);
            poseStack.pushPose();
            poseStack.translate(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ());
            try {
                ModelData data = model.getModelData(level, pos, state, ModelData.EMPTY);
                random.setSeed(seed);
                for (RenderType layer : model.getRenderTypes(state, random, data)) {
                    BufferBuilder builder = builders.get(layer);
                    if (builder == null) continue;
                    renderer.tesselateBlock(level, model, state, pos, poseStack, builder, true, random, seed,
                            OverlayTexture.NO_OVERLAY, data, layer);
                }
            } catch (RuntimeException e) {
                // a broken model of another mod: leave that one ghost out rather than the whole preview
            }
            poseStack.popPose();
        }

        for (Map.Entry<RenderType, BufferBuilder> entry : builders.entrySet()) {
            BufferBuilder.RenderedBuffer rendered = entry.getValue().end();
            if (rendered.isEmpty()) {
                rendered.release();
                continue;
            }
            VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
            vbo.bind();
            vbo.upload(rendered);
            VertexBuffer.unbind();
            buffers.put(entry.getKey(), vbo);
        }
    }

    /**
     * Draws the ghosts over everything (depth test off), so the whole structure shows through terrain and through
     * itself. {@code poseStack} is the level's view pose, not yet moved to the camera.
     */
    void draw(PoseStack poseStack, Matrix4f projection, Vec3 camera, float alpha) {
        if (buffers.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
        Matrix4f modelView = poseStack.last().pose();
        var lightTexture = Minecraft.getInstance().gameRenderer.lightTexture();
        lightTexture.turnOnLightLayer();
        for (RenderType layer : LAYERS) {
            VertexBuffer vbo = buffers.get(layer);
            if (vbo == null) continue;
            layer.setupRenderState();
            ShaderInstance shader = RenderSystem.getShader();
            if (shader != null) {
                // the layer's own state turns blending off for solid blocks; every ghost layer blends
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableDepthTest();
                RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
                vbo.bind();
                vbo.drawWithShader(modelView, projection, shader);
                VertexBuffer.unbind();
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                RenderSystem.enableDepthTest();
            }
            layer.clearRenderState();
        }
        lightTexture.turnOffLightLayer();
        poseStack.popPose();
    }

    void close() {
        for (VertexBuffer vbo : buffers.values()) {
            vbo.close();
        }
        buffers.clear();
    }
}
