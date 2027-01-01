package com.oliver.erydonthemelios.options;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.minecraft.client.gui.GuiGraphics;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.lighting.LevelLightEngine;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Render a draft through the terrain path, including Fabric-only OBJ meshes.
 * Only rebuild on a changed state or model. Rotation reuses the same GPU buffer. */
final class Preview implements AutoCloseable {
    private BlockState state;
    private BakedModel model;
    private VertexBuffer mesh;
    private final Vector3f low = new Vector3f(), high = new Vector3f();

    @Override public void close() {
        if (mesh != null) mesh.close();
        mesh = null;
        state = null;
        model = null;
    }

    private record View(BlockAndTintGetter world, Map<BlockPos,BlockState> pieces) implements BlockAndTintGetter {
        public BlockState getBlockState(BlockPos at) { return pieces.containsKey(at) ? pieces.get(at) : world.getBlockState(at); }
        public BlockEntity getBlockEntity(BlockPos at) { return world.getBlockEntity(at); }
        public FluidState getFluidState(BlockPos at) { return getBlockState(at).getFluidState(); }
        public int getBlockTint(BlockPos at, ColorResolver resolver) { return world.getBlockTint(at, resolver); }
        public float getShade(Direction side, boolean shade) { return 1; }
        public LevelLightEngine getLightEngine() { return world.getLightEngine(); }
        public int getHeight() { return world.getHeight(); }
        public int getMinBuildHeight() { return world.getMinBuildHeight(); }
    }

    // Store texture and tint with a soft three-quarter key light. Exclude world light levels.
    private final class Capture implements VertexConsumer {
        // Renderers can store AO in the alpha byte of solid terrain vertices.
        // Texture alpha still comes from the atlas for cutouts and leaves.
        private final boolean translucent = ItemBlockRenderTypes.getChunkRenderType(state) == RenderType.translucent();
        private final BufferBuilder buffer;
        private boolean pending;
        private float x,y,z,u,v,shade = 1;
        private int red=255,green=255,blue=255,alpha=255;

        Capture(ByteBufferBuilder allocator) {
            low.set(Float.POSITIVE_INFINITY);
            high.set(Float.NEGATIVE_INFINITY);
            buffer = new BufferBuilder(allocator, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        }
        public VertexConsumer addVertex(float x, float y, float z) {
            flush();
            pending = true;
            this.x = x; this.y = y; this.z = z;
            low.x = Math.min(low.x,this.x); low.y = Math.min(low.y,this.y); low.z = Math.min(low.z,this.z);
            high.x = Math.max(high.x,this.x); high.y = Math.max(high.y,this.y); high.z = Math.max(high.z,this.z);
            return this;
        }
        public VertexConsumer setColor(int r, int g, int b, int a) {
            red=r; green=g; blue=b; alpha=translucent ? a : 255;
            return this;
        }
        public VertexConsumer setUv(float u, float v) { this.u=u; this.v=v; return this; }
        public VertexConsumer setUv1(int u, int v) { return this; }
        public VertexConsumer setUv2(int u, int v) { return this; }
        public VertexConsumer setNormal(float x, float y, float z) {
            shade = Math.min(1, .72f + .25f*y - .14f*x + .06f*z);
            return this;
        }
        // 1.21 ends each vertex at the next position or at the end of the batch.
        void flush() {
            if (!pending) return;
            buffer.addVertex(x,y,z).setUv(u,v).setColor((int)(red*shade),(int)(green*shade),(int)(blue*shade),alpha);
            pending = false;
        }
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState source, BlockState target, Property<T> p) {
        return target.setValue(p, source.getValue(p));
    }

    // Bound the preview only. The server still edits the whole connected run.
    private Map<BlockPos,BlockState> parts(Minecraft mc, BlockPos pos, BlockState draft) {
        var pieces = new HashMap<BlockPos,BlockState>();
        pieces.put(pos, draft);
        String path = BuiltInRegistries.BLOCK.getKey(draft.getBlock()).getPath();
        boolean sofa = path.endsWith("_sofa");
        boolean window = path.startsWith("window_") || path.contains("_window_") || path.endsWith("_window");
        if ((!sofa && !window) || !draft.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return pieces;
        var original = mc.level.getBlockState(pos);
        if (!draft.is(original.getBlock())) return pieces;
        var front = original.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var side = front.getClockWise();
        var axes = sofa ? java.util.List.of(side, side.getOpposite())
                : java.util.List.of(Direction.UP, Direction.DOWN, side, side.getOpposite());
        var cells = new ArrayList<BlockPos>();
        cells.add(pos);
        for (int i=0; i<cells.size(); i++) {
            for (var d : axes) {
                var at = cells.get(i).relative(d);
                if (pieces.containsKey(at) || !mc.level.hasChunkAt(at)) continue;
                BlockState other = mc.level.getBlockState(at);
                if (!other.is(original.getBlock()) || other.getValue(BlockStateProperties.HORIZONTAL_FACING) != front
                        || sofa && other != original) continue;
                if (cells.size() >= (sofa ? 6 : 12)) continue;
                for (var p : draft.getProperties()) {
                    if (!draft.getValue(p).equals(original.getValue(p))) other = copy(draft,other,p);
                }
                pieces.put(at,other);
                cells.add(at);
            }
        }
        return pieces;
    }

    private void build(Minecraft mc, BlockState draft, BlockPos pos, BakedModel baked) {
        close();
        state = draft;
        model = baked;
        try (var allocator = new ByteBufferBuilder(65536)) {
            var capture = new Capture(allocator);
            var view = new View(mc.level, parts(mc,pos,draft));
            for (var part : view.pieces.entrySet()) {
                var at = part.getKey();
                var block = part.getValue();
                var stack = new PoseStack();
                stack.translate(at.getX()-pos.getX(),at.getY()-pos.getY(),at.getZ()-pos.getZ());
                var manager = mc.getBlockRenderer();
                manager.getModelRenderer().tesselateBlock(view, manager.getBlockModel(block), block, at, stack, capture, false,
                        RandomSource.create(0), block.getSeed(at), OverlayTexture.NO_OVERLAY);
            }
            capture.flush();
            var built = capture.buffer.build();
            if (built == null) return;
            // Frame the full range once. Recentring each planting level would hide the movement.
            if (draft.hasProperty(BlockStateProperties.LAYERS)) {
                var id = BuiltInRegistries.BLOCK.getKey(draft.getBlock());
                if ("botanikos".equals(id.getNamespace())) {
                    int layers = draft.getValue(BlockStateProperties.LAYERS);
                    if ("mowed_lawn_layer".equals(id.getPath())) {
                        high.y = Math.max(high.y, 1f);
                    } else {
                        low.y -= (layers - 1) / 8f;
                        high.y += (8 - layers) / 8f;
                    }
                }
            }
            mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
            mesh.bind();
            try { mesh.upload(built); } finally { VertexBuffer.unbind(); }
        }
    }

    void draw(GuiGraphics dc, Draft draft, int x, int y, int width, int height, float yaw) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.hasChunkAt(draft.pos)) return;
        var baked = mc.getBlockRenderer().getBlockModel(draft.state());
        if (draft.state() != state || model != baked) build(mc,draft.state(),draft.pos,baked);
        if (mesh == null) return;
        var size = new Vector3f(high).sub(low);
        float radius = Math.max(.25f,(float)Math.hypot(size.x,size.z));
        float scale = Math.min((width-10)/radius, (height-10)/(.93f*size.y+.38f*radius));
        var centre = new Vector3f(high).add(low).mul(.5f);
        var transform = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(dc.pose().last().pose())
                .translate(x+width*.5f,y+height*.5f,100).scale(scale,-scale,Math.min(64,scale))
                .rotateX((float)Math.toRadians(22)).rotateY((float)Math.toRadians(yaw))
                .translate(-centre.x,-centre.y,-centre.z);
        dc.flush();
        dc.enableScissor(x,y,x+width,y+height);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        mesh.bind();
        try { mesh.drawWithShader(transform,RenderSystem.getProjectionMatrix(),RenderSystem.getShader()); }
        finally {
            VertexBuffer.unbind();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            dc.disableScissor();
        }
    }
}
