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

public final class LayoutParams {
    private float biasX;
    private float biasY;
    private float marginLeft;
    private float marginTop;
    private float marginRight;
    private float marginBottom;
    private float weight;

    public LayoutParams() {
        this(0f, 0f, 6f, 6f, 6f, 6f, 0f);
    }

    public LayoutParams(float biasX, float biasY,
                        float marginLeft, float marginTop, float marginRight, float marginBottom,
                        float weight) {
        this.biasX = Math.clamp(biasX, 0f, 1f);
        this.biasY = Math.clamp(biasY, 0f, 1f);
        this.marginLeft = Math.max(0f, marginLeft);
        this.marginTop = Math.max(0f, marginTop);
        this.marginRight = Math.max(0f, marginRight);
        this.marginBottom = Math.max(0f, marginBottom);
        this.weight = Math.max(0f, weight);
    }

    public static LayoutParams of(float biasX, float biasY, float margin) {
        return new LayoutParams(biasX, biasY, margin, margin, margin, margin, 0f);
    }

    public static LayoutParams of(float biasX, float biasY, float l, float t, float r, float b) {
        return new LayoutParams(biasX, biasY, l, t, r, b, 0f);
    }

    public LayoutParams margin(float l, float t, float r, float b) {
        this.marginLeft = Math.max(0f, l);
        this.marginTop = Math.max(0f, t);
        this.marginRight = Math.max(0f, r);
        this.marginBottom = Math.max(0f, b);
        return this;
    }

    public LayoutParams bias(float bx, float by) {
        this.biasX = Math.clamp(bx, 0f, 1f);
        this.biasY = Math.clamp(by, 0f, 1f);
        return this;
    }

    public LayoutParams weight(float weight) {
        this.weight = Math.max(0f, weight);
        return this;
    }

    public LayoutParams copy() {
        return new LayoutParams(biasX, biasY, marginLeft, marginTop, marginRight, marginBottom, weight);
    }

    public void copyFrom(LayoutParams other) {
        this.biasX = other.biasX;
        this.biasY = other.biasY;
        this.marginLeft = other.marginLeft;
        this.marginTop = other.marginTop;
        this.marginRight = other.marginRight;
        this.marginBottom = other.marginBottom;
        this.weight = other.weight;
    }

    public float biasX() {
        return biasX;
    }

    public float biasY() {
        return biasY;
    }

    public void setBiasX(float biasX) {
        this.biasX = Math.clamp(biasX, 0f, 1f);
    }

    public void setBiasY(float biasY) {
        this.biasY = Math.clamp(biasY, 0f, 1f);
    }

    public float marginLeft() {
        return marginLeft;
    }

    public float marginTop() {
        return marginTop;
    }

    public float marginRight() {
        return marginRight;
    }

    public float marginBottom() {
        return marginBottom;
    }

    public float marginHorizontal() {
        return marginLeft + marginRight;
    }

    public float marginVertical() {
        return marginTop + marginBottom;
    }

    public float weight() {
        return weight;
    }

    public void setWeight(float weight) {
        this.weight = Math.max(0f, weight);
    }
}
