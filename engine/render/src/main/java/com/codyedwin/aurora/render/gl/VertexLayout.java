package com.codyedwin.aurora.render.gl;

import java.util.ArrayList;
import java.util.List;

/**
 * Interleaved vertex layout: an ordered list of float attributes with explicit shader locations.
 * Attribute offsets are assigned sequentially in units of floats.
 */
public final class VertexLayout {
    public static final class Attribute {
        public final int location;
        public final int components;
        public final int offsetFloats;

        Attribute(int location, int components, int offsetFloats) {
            this.location = location;
            this.components = components;
            this.offsetFloats = offsetFloats;
        }
    }

    public static final class Builder {
        private final List<Attribute> attrs = new ArrayList<>();
        private int nextLocation;
        private int offset;

        public Builder add(int components) {
            return add(nextLocation++, components);
        }

        public Builder add(int location, int components) {
            attrs.add(new Attribute(location, components, offset));
            offset += components;
            nextLocation = Math.max(nextLocation, location + 1);
            return this;
        }

        public VertexLayout build() {
            return new VertexLayout(attrs.toArray(new Attribute[0]));
        }
    }

    private final Attribute[] attributes;
    private final int strideFloats;

    private VertexLayout(Attribute[] attributes) {
        this.attributes = attributes;
        this.strideFloats = attributes.length == 0 ? 0 : attributes[attributes.length - 1].offsetFloats + attributes[attributes.length - 1].components;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Attribute[] attributes() {
        return attributes;
    }

    public int strideFloats() {
        return strideFloats;
    }

    public int strideBytes() {
        return strideFloats * 4;
    }

    public int vertexCount(int floatArrayLength) {
        return strideFloats == 0 ? 0 : floatArrayLength / strideFloats;
    }
}
