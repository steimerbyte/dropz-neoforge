package dev.lazurite.transporter.impl.pattern;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lazurite.transporter.api.Disassembler;
import dev.lazurite.transporter.api.pattern.Pattern;
import dev.lazurite.transporter.impl.pattern.model.Quad;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Captures the vertices a model renderer writes into it and groups them into {@link Quad}s.
 * <p>
 * The original implementation extended {@link com.mojang.blaze3d.vertex.BufferBuilder} with a
 * 2 MiB backing buffer and a {@code LINES} vertex format just to receive vertices. A plain
 * {@link VertexConsumer} does the same job without the allocation, and does not break when
 * Mojang changes the builder API.
 *
 * @see Disassembler
 * @see Quad
 */
public class QuadConsumer implements VertexConsumer, Pattern {

    private final List<Quad> quads = new ArrayList<>();
    private final List<Vec3> points = new ArrayList<>(4);

    public static QuadConsumer create() {
        return new QuadConsumer();
    }

    @Override
    public @NotNull VertexConsumer addVertex(float x, float y, float z) {
        points.add(new Vec3(x, y, z));

        if (points.size() == 4) {
            quads.add(new Quad(points));
            points.clear();
        }

        return this;
    }

    @Override
    public @NotNull VertexConsumer setColor(int red, int green, int blue, int alpha) {
        return this;
    }

    @Override
    public @NotNull VertexConsumer setUv(float u, float v) {
        return this;
    }

    @Override
    public @NotNull VertexConsumer setUv1(int u, int v) {
        return this;
    }

    @Override
    public @NotNull VertexConsumer setUv2(int u, int v) {
        return this;
    }

    @Override
    public @NotNull VertexConsumer setNormal(float x, float y, float z) {
        return this;
    }

    @Override
    public List<Quad> getQuads() {
        return this.quads;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof QuadConsumer quadConsumer) {
            return quadConsumer.getQuads().equals(getQuads());
        }

        return false;
    }

    public MultiBufferSource asProvider() {
        return new Provider(this);
    }

    private record Provider(QuadConsumer pattern) implements MultiBufferSource {
        @Override
        public @NotNull VertexConsumer getBuffer(@NotNull RenderType type) {
            return pattern;
        }
    }
}
