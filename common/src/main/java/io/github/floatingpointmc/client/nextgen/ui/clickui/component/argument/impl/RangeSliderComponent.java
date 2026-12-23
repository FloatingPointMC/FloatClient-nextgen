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

package io.github.floatingpointmc.client.nextgen.ui.clickui.component.argument.impl;

import io.github.floatingpointmc.client.nextgen.language.LanguageManager;
import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.RangeSlider;

public class RangeSliderComponent extends SliderControl<RangeSlider> {
    public RangeSliderComponent(Module parent, RangeSlider argument) {
        super(parent, argument, true);
    }

    @Override
    protected double low() {
        return (argument.getMinValue() - argument.getMinimum()) / (argument.getMaximum() - argument.getMinimum());
    }

    @Override
    protected double high() {
        return (argument.getMaxValue() - argument.getMinimum()) / (argument.getMaximum() - argument.getMinimum());
    }

    @Override
    protected String valueLabel() {
        return FORMAT.format(argument.getMinValue()) + "–" + FORMAT.format(argument.getMaxValue());
    }

    @Override
    protected void update(double fraction, boolean upper) {
        double value = argument.getMinimum() + fraction * (argument.getMaximum() - argument.getMinimum());
        if (upper) argument.setMaxValue(Math.max(value, argument.getMinValue()));
        else argument.setMinValue(Math.min(value, argument.getMaxValue()));
    }
}
