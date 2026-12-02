package io.ticticboom.mods.mm.client.tool;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.builder.AssemblyPlanner;
import io.ticticboom.mods.mm.builder.structure.BuildableStructure;
import io.ticticboom.mods.mm.builder.structure.BuildableStructureRegistry;
import io.ticticboom.mods.mm.controller.machine.register.MachineControllerBlockEntity;
import io.ticticboom.mods.mm.structure.StructureModel;
import io.ticticboom.mods.mm.tool.FixedBuildPlan;
import io.ticticboom.mods.mm.tool.ToolBuildPlan;
import io.ticticboom.mods.mm.tool.ToolBuilds;
import io.ticticboom.mods.mm.tool.ToolData;
import io.ticticboom.mods.mm.tool.ToolTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Client-only preview of what the multiblock tool would build where the crosshair is: translucent ghost blocks, red
 * boxes on obstructed positions and one outline around it all (green, red when anything is in the way). Also
 * outlines a machine about to be dismantled in red. The plan comes from the same {@link ToolBuildPlan#create} the
 * server uses; it is rebuilt on the client tick only when its inputs change (or every {@link #REFRESH_TICKS}), never
 * per frame. Tier preferences and the available blocks are not part of the cache key: changes to them (made in the
 * tool's screen, or by picking blocks up) show within {@link #REFRESH_TICKS}.
 */
@Mod.EventBusSubscriber(modid = Ref.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ToolHologramRenderer {
    /** The ghosts on the GPU; re-baked only when {@link #ghosts} changes. */
    private static final HologramMesh MESH = new HologramMesh();
    private static boolean meshDirty;
    /** How often an unchanged plan is rebuilt anyway, to follow blocks placed or broken around it. */
    private static final int REFRESH_TICKS = 10;

    // inputs of the cached plan
    private static BlockPos keyPos;
    private static Direction keyFace;
    private static Direction keyFacing;
    private static int keyTurns;
    /** The selected structure: a {@link StructureModel} or another mod's {@link BuildableStructure}. */
    private static Object keyStructure;
    private static long keyBucket;
    private static boolean planCached;
    // the cached plan: ghosts to draw, obstructed positions, the whole outline (null = nothing to show)
    private static List<AssemblyPlanner.Planned> ghosts = List.of();
    private static List<BlockPos> obstructed = List.of();
    private static AABB bounds;

    private ToolHologramRenderer() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Level level = mc.level;
        if (player == null || level == null) {
            clear();
            return;
        }
        ItemStack tool = ToolKeys.heldTool(player);
        Object structure = tool.isEmpty() ? null : ToolBuilds.selectedStructure(tool);
        if (structure == null && !tool.isEmpty()) {
            ResourceLocation builderId = ToolData.builderStructure(tool);
            // a generated machine is keyed by its (stable) definition; its settings are read when the plan is made
            var machine = builderId == null ? null : io.ticticboom.mods.mm.builder.structure.generated.GeneratedStructures.get(builderId);
            structure = machine != null ? machine : builderId == null ? null : BuildableStructureRegistry.CLIENT.get(builderId);
        }
        ToolTarget target = structure == null ? null : ToolTarget.resolve(player, tool, ToolPlacementSettings.range());
        if (target == null
                || !ToolKeys.dismantleHighlight(level).isEmpty()
                || (ToolData.anchor(tool) == null && structure instanceof StructureModel
                    && level.getBlockEntity(target.pos()) instanceof MachineControllerBlockEntity)) {
            // a controller is completed in place (or opened), not built next to
            clear();
            return;
        }
        BlockPos pos = target.pos();
        Direction face = target.face();
        Direction facing = target.facing();
        int turns = ToolData.extraTurns(tool);
        long bucket = level.getGameTime() / REFRESH_TICKS;
        if (planCached && pos.equals(keyPos) && face == keyFace && facing == keyFacing && turns == keyTurns
                && structure == keyStructure && bucket == keyBucket) {
            return;
        }
        keyPos = pos.immutable();
        keyFace = face;
        keyFacing = facing;
        keyTurns = turns;
        keyStructure = structure;
        keyBucket = bucket;
        rebuild(level, player, tool, structure);
    }

    private static void rebuild(Level level, Player player, ItemStack tool, Object structure) {
        AssemblyPlanner.Plan steps;
        List<BlockPos> planObstructed;
        if (structure instanceof BuildableStructure || structure instanceof io.ticticboom.mods.mm.builder.structure.generated.GeneratedMachine) {
            // as the server will build it: the tool's settings (generated machines) and variant picks
            ResourceLocation id = structure instanceof BuildableStructure builder ? builder.id()
                    : ((io.ticticboom.mods.mm.builder.structure.generated.GeneratedMachine) structure).id();
            BuildableStructure built = io.ticticboom.mods.mm.builder.structure.BuilderStructures.resolve(id, tool,
                    BuildableStructureRegistry.CLIENT, io.ticticboom.mods.mm.builder.structure.variant.VariantRules.CLIENT);
            if (built == null) {
                clear();
                return;
            }
            FixedBuildPlan plan = FixedBuildPlan.create(level, built, keyPos, keyFace, keyFacing, keyTurns);
            steps = plan.plan();
            planObstructed = plan.obstructed();
        } else {
            ToolBuildPlan plan = ToolBuildPlan.create(level, (StructureModel) structure, keyPos, keyFace, keyFacing, keyTurns,
                    ToolData.tiers(tool), ToolBuildPlan.availableSnapshot(player, tool));
            if (plan == null) {
                clear();
                return;
            }
            steps = plan.plan();
            planObstructed = plan.obstructed();
        }
        if (steps.steps().isEmpty()) {
            clear();
            return;
        }
        Set<BlockPos> blocked = new HashSet<>(planObstructed);
        var toDraw = new ArrayList<AssemblyPlanner.Planned>();
        AABB box = null;
        for (AssemblyPlanner.Planned step : steps.steps()) {
            AABB cell = new AABB(step.pos());
            box = box == null ? cell : box.minmax(cell);
            if (!ToolTarget.usablePosition(level, step.pos())) continue;
            BlockState existing = level.getBlockState(step.pos());
            // blocks already in place need no ghost
            if (!blocked.contains(step.pos()) && !existing.is(step.state().getBlock()) && !step.accepted().contains(existing.getBlock())) {
                toDraw.add(step);
            }
        }
        // the plan is remade every few ticks; the mesh only when what it shows actually changed
        if (!toDraw.equals(ghosts)) {
            meshDirty = true;
        }
        ghosts = toDraw;
        obstructed = planObstructed;
        bounds = toDraw.isEmpty() && planObstructed.isEmpty() ? null : box;
        planCached = true;
    }

    private static void clear() {
        if (!ghosts.isEmpty()) {
            // client tick runs on the render thread, so the GPU buffers can go right away
            MESH.close();
            meshDirty = false;
        }
        ghosts = List.of();
        obstructed = List.of();
        bounds = null;
        planCached = false;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }
        List<BlockPos> dismantle = ToolKeys.dismantleHighlight(level);
        if (bounds == null && dismantle.isEmpty()) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        if (bounds != null) {
            if (meshDirty) {
                MESH.rebuild(ghosts);
                meshDirty = false;
            }
            MESH.draw(poseStack, event.getProjectionMatrix(), camera, HologramShapes.pulseAlpha(net.minecraft.Util.getMillis()));
        }
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        if (bounds != null) {
            for (BlockPos pos : obstructed) {
                LevelRenderer.renderLineBox(poseStack, lines, new AABB(pos).inflate(0.01D), 1.0F, 0.0F, 0.0F, 1.0F);
            }
            // corner brackets: light blue while the area is free, red when something is in the way
            boolean clear = obstructed.isEmpty();
            renderBrackets(poseStack, lines, bounds.inflate(0.02D), clear ? 0x55 / 255f : 1.0F, clear ? 0xCC / 255f : 0.0F,
                    clear ? 1.0F : 0.0F);
        }
        for (BlockPos pos : dismantle) {
            LevelRenderer.renderLineBox(poseStack, lines, new AABB(pos).inflate(0.01D), 1.0F, 0.1F, 0.1F, 1.0F);
        }
        buffers.endBatch(RenderType.lines());
        if (bounds != null) {
            Component name = structureName(keyStructure);
            if (name != null) {
                renderLabel(poseStack, buffers, event.getCamera(), mc.font, name);
                buffers.endBatch();
            }
        }
        poseStack.popPose();
    }

    private static void renderBrackets(PoseStack poseStack, VertexConsumer lines, AABB box, float r, float g, float b) {
        PoseStack.Pose pose = poseStack.last();
        for (float[] s : HologramShapes.cornerSegments(box)) {
            float nx = s[3] - s[0];
            float ny = s[4] - s[1];
            float nz = s[5] - s[2];
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (length <= 0) continue;
            nx /= length;
            ny /= length;
            nz /= length;
            lines.vertex(pose.pose(), s[0], s[1], s[2]).color(r, g, b, 1.0F).normal(pose.normal(), nx, ny, nz).endVertex();
            lines.vertex(pose.pose(), s[3], s[4], s[5]).color(r, g, b, 1.0F).normal(pose.normal(), nx, ny, nz).endVertex();
        }
    }

    @Nullable
    private static Component structureName(@Nullable Object structure) {
        if (structure instanceof StructureModel model) return Component.literal(model.name());
        if (structure instanceof BuildableStructure builder) return builder.displayName();
        if (structure instanceof io.ticticboom.mods.mm.builder.structure.generated.GeneratedMachine machine) {
            return Component.translatableWithFallback(BuildableStructure.langKey(machine.id()), BuildableStructure.fallbackName(machine.id()));
        }
        return null;
    }

    /** The structure's name half a block over the outline's top centre, facing the camera like a name tag. */
    private static void renderLabel(PoseStack poseStack, MultiBufferSource buffers, Camera camera, Font font, Component name) {
        poseStack.pushPose();
        poseStack.translate((bounds.minX + bounds.maxX) / 2, bounds.maxY + 0.5, (bounds.minZ + bounds.maxZ) / 2);
        poseStack.mulPose(camera.rotation());
        poseStack.scale(-0.025F, -0.025F, 0.025F);
        font.drawInBatch(name, -font.width(name) / 2f, 0, 0xFF55CCFF, false, poseStack.last().pose(), buffers,
                Font.DisplayMode.SEE_THROUGH, 0x40000000, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }
}
