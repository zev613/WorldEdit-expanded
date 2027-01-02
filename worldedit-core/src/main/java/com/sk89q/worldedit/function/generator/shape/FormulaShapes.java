/*
 * WorldEdit, a Minecraft world manipulation toolkit
 * Copyright (C) sk89q <http://www.sk89q.com>
 * Copyright (C) WorldEdit team and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.sk89q.worldedit.function.generator.shape;

import com.google.common.collect.ImmutableList;
import com.sk89q.worldedit.internal.expression.Expression;
import com.sk89q.worldedit.internal.expression.ExpressionException;
import com.sk89q.worldedit.math.Vector3;

import java.util.List;

/**
 * Named shapes made from well-known {@code //generate} formulas, so nobody has to type them.
 *
 * <p>
 * Each formula is evaluated with x, y and z running from -1 to 1 across the shape.
 * </p>
 */
public final class FormulaShapes {

    public static final String FORMULAS = "Formulas";

    private static final int EVALUATION_TIMEOUT_MS = 10_000;

    private FormulaShapes() {
    }

    private static final class Formula extends NamedShape {
        private final String expression;

        Formula(String name, List<String> aliases, String description, String expression) {
            super(name, aliases, FORMULAS, description, List.of());
            this.expression = expression;
        }

        @Override
        public ShapeInstance create(ShapeParameters parameters, Vector3 radii) {
            Expression compiled;
            try {
                compiled = Expression.compile(expression, "x", "y", "z");
            } catch (ExpressionException e) {
                throw new IllegalStateException("The formula of " + getName() + " is broken", e);
            }
            return (ShapeInstance.Implicit) (x, y, z) -> {
                try {
                    return compiled.evaluate(new double[] { x, y, z }, EVALUATION_TIMEOUT_MS) > 0;
                } catch (ExpressionException e) {
                    throw new IllegalStateException("The formula of " + getName() + " failed", e);
                }
            };
        }
    }

    /**
     * A flat Fibonacci spiral: quarter circles drawn in squares whose sides are 55, 34, 21, 13... of an
     * 89 by 55 golden rectangle.
     */
    private static final class GoldenRatio extends NamedShape {
        private static final int LONG_SIDE = 89;
        private static final int SHORT_SIDE = 55;
        private static final int ARCS = 10;

        GoldenRatio() {
            super("golden_ratio", List.of("goldenratio", "fibonacci"), FORMULAS,
                "A flat Fibonacci spiral of quarter circles. Give it golden proportions, e.g. 45,1,28",
                List.of(
                    new ShapeParameter("height", 1, 1, 256, "Height of the spiral wall in blocks"),
                    new ShapeParameter("thickness", 1, 1, 32, "Thickness of the line in blocks")));
        }

        @Override
        public ShapeInstance create(ShapeParameters parameters, Vector3 radii) {
            double height = parameters.get("height");
            // One block, measured in the units of the 89 by 55 rectangle.
            double block = LONG_SIDE / Math.max(1, 2 * radii.x());
            double halfLine = Math.max(0.6, 0.75 * block * parameters.get("thickness"));
            return (ShapeInstance.Implicit) (x, y, z) -> {
                // Layers are counted up from the bottom of the shape, starting at 0.
                if (Math.round((y + 1) * radii.y()) >= height) {
                    return false;
                }
                double px = (x + 1) / 2 * LONG_SIDE;
                double pz = (z + 1) / 2 * SHORT_SIDE;
                // Peel squares off the rectangle: left, top, right, bottom, and so on inwards.
                double x0 = 0;
                double z0 = 0;
                double w = LONG_SIDE;
                double h = SHORT_SIDE;
                for (int i = 0; i < ARCS; i++) {
                    double side;
                    double centreX;
                    double centreZ;
                    double squareX;
                    double squareZ;
                    switch (i % 4) {
                        case 0 -> {
                            side = h;
                            centreX = x0 + side;
                            centreZ = z0;
                            squareX = x0;
                            squareZ = z0;
                            x0 += side;
                            w -= side;
                        }
                        case 1 -> {
                            side = w;
                            centreX = x0;
                            centreZ = z0 + h - side;
                            squareX = x0;
                            squareZ = centreZ;
                            h -= side;
                        }
                        case 2 -> {
                            side = h;
                            centreX = x0 + w - side;
                            centreZ = z0 + side;
                            squareX = centreX;
                            squareZ = z0;
                            w -= side;
                        }
                        default -> {
                            side = w;
                            centreX = x0 + side;
                            centreZ = z0 + side;
                            squareX = x0;
                            squareZ = z0;
                            z0 += side;
                            h -= side;
                        }
                    }
                    if (px >= squareX - halfLine && px <= squareX + side + halfLine
                        && pz >= squareZ - halfLine && pz <= squareZ + side + halfLine
                        && Math.abs(Math.hypot(px - centreX, pz - centreZ) - side) < halfLine) {
                        return true;
                    }
                }
                return false;
            };
        }
    }

    private static NamedShape formula(String name, List<String> aliases, String description, String expression) {
        return new Formula(name, aliases, description, expression);
    }

    /**
     * Create the list of formula shapes.
     *
     * @return the shapes
     */
    public static List<NamedShape> create() {
        return ImmutableList.of(
            formula("twisted_torus", List.of("twistedtorus"), "A ring that twists around the vertical axis",
                "rotate(x,z,pi*y); (0.7-sqrt(x^2+y^2))^2+z^2 < 0.2^2"),
            formula("tree", List.of("trunk"), "A gnarled tree trunk with flaring roots",
                "(0.5+sin(atan2(x,z)*8)*0.2)*(sqrt(x*x+z*z)/0.5)^(-2)-1.2 > y"),
            formula("sine_wave", List.of("sinewave"), "A block of parallel waves",
                "y < sin(x*5)/2"),
            formula("flower", List.of(), "A six-petal flower column",
                "x^2+z^2 < (0.6+0.2*sin(6*atan2(x,z)))^2"),
            formula("stairs", List.of("sawtooth"), "Large sawtooth steps",
                "y > ((x+1.25)%0.5-0.25)*2"),
            formula("grid", List.of(), "A repeating grid of walls",
                "abs(sin(10*x)*cos(10*z)) < 0.1"),
            formula("spiral_staircase", List.of("spiralstaircase"), "A spiral that tapers to a point at the top",
                "turns=4; phase=pi/44; A0=0.40; A1=0.0; r=0.18; t=y; th=2*pi*turns*t+phase; A=A0+(A1-A0)*t;"
                    + " x+=sin(th)*A; z+=cos(th)*A; return x*x+z*z < r*r"),
            formula("spiral_ramp", List.of("spiralramp"), "A ramp spiralling outwards as it rises",
                "turns=2; a=0.2; b=0.105; t=(y+1)/2; th=2*pi*turns*t; r=a*exp(b*th);"
                    + " x+=sin(th)*r; z+=cos(th)*r; return x*x+z*z < 0.05"),
            formula("golden_spiral", List.of("goldenspiral"), "A rising column that winds outwards along a golden spiral",
                "turns=2; phi=1.618; theta=pi*turns*(y+1); r=0.8*phi^((theta-2*pi*turns)/(pi/2));"
                    + " x+=cos(theta)*r; z+=sin(theta)*r; return x*x+z*z < 0.012"),
            new GoldenRatio(),
            formula("hollow_spiral", List.of("hollowspiral"), "A thin spiralling tube",
                "((x-0.4*sin(y*5))^2+(z-0.4*cos(y*5))^2-0.04)^2 < 0.00007"),
            formula("vine", List.of(), "A flattened column winding around the vertical axis",
                "rotate(x,z,pi*y); z/=1.5; x-=0.5; x^2+z^2 < 0.27^2"),
            formula("square_helix", List.of("squarehelix"), "A square double helix",
                "abs(cos(atan2(x,z)+y*pi)) > max(abs(x),abs(z))"),
            formula("tornado", List.of("funnel"), "A tornado funnel",
                "((atan2(x,z)+(y-1)*20+1/(x*x+z*z))*(atan2(x,z)+6.2832+(y-1)*20+1/(x*x+z*z)))^2 < 2"),
            formula("tesseract", List.of(), "A hollow cube-within-a-cube frame",
                "((x^4+y^4+z^4-x*x-y*y-z*z)^2-0.2)^2 < 0.001"),
            formula("fancy_cube", List.of("fancycube"), "A rounded cube shell with rippled faces",
                "(x^4+y^4+z^4-0.6+cos(32*atan2(x,z))/32+cos(32*atan2(y,z))/32+cos(32*atan2(x,y))/32)^2 < 0.002"),
            formula("hanging_roof", List.of("hangingroof"), "A curved hanging tower roof",
                "((x*x+y*y*y*5+z*z-2.3)*(x*x+z*z-0.5))^2 < 0.02"),
            formula("bridge", List.of(), "An ornate bridge with a pointed arch",
                "(((x^4-0.6+y)^2 < 0.05*x^2)+((x^2/5-y+0.75)^2 < 0.02))*(z*z*9 < 8)*(y*9 < 8)+(z*z*7 > 6)*(y*9 > 8)"),
            formula("vase", List.of(), "A vase with a base",
                "((x*x-y^5+z*z-1)^2 < 0.005)+((x^2+z^2+(y+0.99)^2*1500-0.4)^2 < 0.3)"),
            formula("pumpkin", List.of(), "A ribbed pumpkin shell",
                "(x^2+1.5*y^2+z^2-(0.7+0.05*cos(16*atan2(x,z))))^2 < 0.01")
        );
    }
}
