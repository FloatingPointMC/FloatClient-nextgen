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

import io.github.floatingpointmc.client.nextgen.module.Module;
import io.github.floatingpointmc.client.nextgen.module.argument.impl.Slider;

public class SliderComponent extends SliderControl<Slider> {
    public SliderComponent(Module parent, Slider argument) {
        super(parent, argument, false);
    }

    @Override
    protected double low() {
        return 0;
    }

    @Override
    protected double high() {
        double span = argument.getMaximum() - argument.getMinimum();
        return span <= 0 ? 0 : Math.clamp((argument.getValue() - argument.getMinimum()) / span, 0, 1);
    }

    @Override
    protected String valueLabel() {
        return FORMAT.format(argument.getValue());
    }

    @Override
    protected void update(double fraction, boolean upper) {
        argument.setValue(argument.getMinimum() + fraction * (argument.getMaximum() - argument.getMinimum()));
    }
}
