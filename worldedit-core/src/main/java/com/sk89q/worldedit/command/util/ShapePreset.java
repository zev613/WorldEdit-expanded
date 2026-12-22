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

package com.sk89q.worldedit.command.util;

/**
 * Ready-made shapes for the {@code //shape} command.
 *
 * <p>
 * Each preset is a {@code //generate} expression evaluated in the normalized
 * coordinate space of the selection, where every axis runs from -1 to 1.
 * </p>
 */
public enum ShapePreset {
    TORUS("A vertical ring doughnut", false,
        "(0.75-sqrt(x^2+y^2))^2+z^2 < 0.25^2"),
    TWISTED_TORUS("A ring that twists around the vertical axis", false,
        "rotate(x,z,pi*y); (0.7-sqrt(x^2+y^2))^2+z^2 < 0.2^2"),
    HEART("A heart", false,
        "(z/2)^2+x^2+(5*y/4-sqrt(abs(x)))^2 < 0.6"),
    EGG("An egg", false,
        "y^2/9+x^2/6*(1/(1-0.4*y))+z^2/6*(1/(1-0.4*y)) < 0.08"),
    HYPERBOLOID("A circular hyperboloid", false,
        "-(z^2/12)+(y^2/4)-(x^2/12) > -0.03"),
    BOWL("A filled paraboloid bowl", false,
        "x^2+z^2 < y"),
    TREE("A gnarled hollow tree trunk with flaring roots", true,
        "(0.5+sin(atan2(x,z)*8)*0.2)*(sqrt(x*x+z*z)/0.5)^(-2)-1.2 < y"),
    SINE_WAVE("A sheet of parallel sine waves", true,
        "sin(x*5)/2 < y"),
    RIPPLE("A sheet of circular ripples", true,
        "cos(sqrt(x^2+z^2)*5)/2 < y"),
    FLOWER("A six-petal flower column", false,
        "x^2+z^2 < (0.6+0.2*sin(6*atan2(x,z)))^2"),
    STAIRS("Large sawtooth steps", false,
        "y > ((x+1.25)%0.5-0.25)*2"),
    GRID("A repeating grid of walls", false,
        "abs(sin(10*x)*cos(10*z)) < 0.1"),
    SPIRAL_STAIRCASE("A spiral that tapers to a point at the top", false,
        "turns=4; phase=pi/44; A0=0.40; A1=0.0; r=0.18; t=y; th=2*pi*turns*t+phase; A=A0+(A1-A0)*t;"
            + " x+=sin(th)*A; z+=cos(th)*A; return x*x+z*z < r*r"),
    SPIRAL_RAMP("A tree-like ramp spiralling outwards as it rises", false,
        "turns=2; a=0.2; b=0.105; t=(y+1)/2; th=2*pi*turns*t; r=a*exp(b*th);"
            + " x+=sin(th)*r; z+=cos(th)*r; return x*x+z*z < 0.05"),
    GOLDEN_SPIRAL("A rising column that winds outwards along a golden spiral", false,
        "turns=2; phi=1.618; theta=pi*turns*(y+1); r=0.8*phi^((theta-2*pi*turns)/(pi/2));"
            + " x+=cos(theta)*r; z+=sin(theta)*r; return x*x+z*z < 0.012"),
    GOLDEN_RATIO("A flat Fibonacci spiral of ten quarter circles; select an 89:55 area (long side on X)", false,
        "px=(x+1)/2*89; pz=(z+1)/2*55; x0=0; z0=0; w=89; h=55; hit=0;"
            + " for (i=0; i<10; ++i) {"
            + " d=i%4;"
            + " if (d==0) { s=h; cx=x0+s; cz=z0; sx=x0; sz=z0; x0+=s; w-=s; }"
            + " else if (d==1) { s=w; cx=x0; cz=z0+h-s; sx=x0; sz=cz; h-=s; }"
            + " else if (d==2) { s=h; cx=x0+w-s; cz=z0+s; sx=cx; sz=z0; w-=s; }"
            + " else { s=w; cx=x0+s; cz=z0+s; sx=x0; sz=z0; z0+=s; h-=s; }"
            + " if (px>=sx-0.5 && px<=sx+s+0.5 && pz>=sz-0.5 && pz<=sz+s+0.5"
            + " && abs(sqrt((px-cx)^2+(pz-cz)^2)-s)<0.6) { hit=1; }"
            + " }"
            + " return hit"),
    HOLLOW_SPIRAL("A thin spiralling tube", false,
        "((x-0.4*sin(y*5))^2+(z-0.4*cos(y*5))^2-0.04)^2 < 0.00007"),
    VINE("A flattened column winding around the vertical axis", false,
        "rotate(x,z,pi*y); z/=1.5; x-=0.5; x^2+z^2 < 0.27^2"),
    SQUARE_HELIX("A square double helix", false,
        "abs(cos(atan2(x,z)+y*pi)) > max(abs(x),abs(z))"),
    DOUBLE_HELIX("A DNA-style double helix with rungs", false,
        "((((x-(sin(y*5)/1.5))^2+(z-(cos(y*5)/1.5))^2) < 0.04)"
            + " + (((x+(sin(y*5)/1.5))^2+(z+(cos(y*5)/1.5))^2) < 0.04)"
            + " + (((y+1)%0.125 < 0.025)"
            + " * ((((sin(y*5)*sqrt(x^2+z^2)-x)^2+(cos(y*5)*sqrt(x^2+z^2)-z)^2) < 0.005)"
            + " + (((sin(y*5)*sqrt(x^2+z^2)+x)^2+(cos(y*5)*sqrt(x^2+z^2)+z)^2) < 0.005))))"
            + " * ((x^2+z^2) < 0.5)"),
    CORKSCREW("A corkscrew drill", false,
        "(atan2(x,z)+y*8*pi+10*pi)%(pi/6) < 0.1 && sqrt(x^2+z^2) < 1"),
    TORNADO("A tornado funnel", false,
        "((atan2(x,z)+(y-1)*20+1/(x*x+z*z))*(atan2(x,z)+6.2832+(y-1)*20+1/(x*x+z*z)))^2 < 2"),
    TESSERACT("A hollow cube-within-a-cube frame", false,
        "((x^4+y^4+z^4-x*x-y*y-z*z)^2-0.2)^2 < 0.001"),
    FANCY_CUBE("A rounded cube shell with rippled faces", false,
        "(x^4+y^4+z^4-0.6+cos(32*atan2(x,z))/32+cos(32*atan2(y,z))/32+cos(32*atan2(x,y))/32)^2 < 0.002"),
    HANGING_ROOF("A curved hanging tower roof", false,
        "((x*x+y*y*y*5+z*z-2.3)*(x*x+z*z-0.5))^2 < 0.02"),
    ARCH("A bridge arch with side walls", false,
        "(y > -(x^2)+0.85)*(z*z < 0.95)*(y < 0.95)+(z*z > 0.85)*(y > 0.9)"),
    BRIDGE("An ornate bridge with a pointed arch", false,
        "(((x^4-0.6+y)^2 < 0.05*x^2)+((x^2/5-y+0.75)^2 < 0.02))*(z*z*9 < 8)*(y*9 < 8)+(z*z*7 > 6)*(y*9 > 8)"),
    STAR("A six-pointed spike star", false,
        "((x^2+y^2+(z/9)^2-0.01)*((x/9)^2+y^2+z^2-0.01)*(x^2+(y/9)^2+z^2-0.01))^2 < 9^-6"),
    VASE("A vase with a base", false,
        "((x*x-y^5+z*z-1)^2 < 0.005)+((x^2+z^2+(y+0.99)^2*1500-0.4)^2 < 0.3)"),
    PUMPKIN("A ribbed pumpkin shell", false,
        "(x^2+1.5*y^2+z^2-(0.7+0.05*cos(16*atan2(x,z))))^2 < 0.01");

    private final String description;
    private final boolean surfaceOnly;
    private final String expression;

    ShapePreset(String description, boolean surfaceOnly, String expression) {
        this.description = description;
        this.surfaceOnly = surfaceOnly;
        this.expression = expression;
    }

    /**
     * Get a short description of the shape.
     *
     * @return the description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Check whether the shape is an open surface that only makes sense
     * when generated hollow.
     *
     * @return true if the shape should always be generated hollow
     */
    public boolean isSurfaceOnly() {
        return surfaceOnly;
    }

    /**
     * Get the expression that generates the shape.
     *
     * @return the expression
     */
    public String getExpression() {
        return expression;
    }
}
