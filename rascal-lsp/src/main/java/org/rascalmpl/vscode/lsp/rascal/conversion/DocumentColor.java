/*
 * Copyright (c) 2018-2025, NWO-I CWI and Swat.engineering
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice,
 * this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 * this list of conditions and the following disclaimer in the documentation
 * and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 */
package org.rascalmpl.vscode.lsp.rascal.conversion;

import org.eclipse.lsp4j.Color;
import org.rascalmpl.values.IRascalValueFactory;
import org.rascalmpl.vscode.lsp.parametric.model.RascalADTs;

import io.usethesource.vallang.IConstructor;
import io.usethesource.vallang.IInteger;
import io.usethesource.vallang.IValueFactory;
import io.usethesource.vallang.type.Type;
import io.usethesource.vallang.type.TypeFactory;
import io.usethesource.vallang.type.TypeStore;

/**
 * Translates the Rascal representation of colors to the LSP representation and back.
 */
public class DocumentColor {
    private static final IValueFactory VF = IRascalValueFactory.getInstance();
    private static final TypeFactory TF = TypeFactory.getInstance();
    private static final TypeStore store = new TypeStore();

    // Create "rgbaColor" constructor of "Color" so we can pass LSP colors to the colorPresentation service
    private static final Type colorConstructor = TF.constructor(store,
            TF.abstractDataType(store, "Color"), RascalADTs.ColorFields.RGBA_COLOR, TF.integerType(), RascalADTs.ColorFields.R,
            TF.integerType(), RascalADTs.ColorFields.G, TF.integerType(), RascalADTs.ColorFields.B,
            TF.integerType(), RascalADTs.ColorFields.A);

    // hide constructor for static class
    private DocumentColor() { }

    public static Color toLSP(IConstructor color) {
        // Rascal components are ints in [0, 255], LSP components are doubles in [0, 1]
        return new Color(
            ((IInteger) color.get(RascalADTs.ColorFields.R)).intValue() / 255.0,
            ((IInteger) color.get(RascalADTs.ColorFields.G)).intValue() / 255.0,
            ((IInteger) color.get(RascalADTs.ColorFields.B)).intValue() / 255.0,
            ((IInteger) color.get(RascalADTs.ColorFields.A)).intValue() / 255.0);
    }

    public static IConstructor toRascal(Color color) {
        // LSP components are doubles in [0, 1], Rascal components are ints in [0, 255]
        var r = Math.round(color.getRed() * 255.0);
        var g = Math.round(color.getGreen() * 255.0);
        var b = Math.round(color.getBlue() * 255.0);
        var a = Math.round(color.getAlpha() * 255.0);
        return VF.constructor(colorConstructor, VF.integer(r), VF.integer(g), VF.integer(b), VF.integer(a));
    }
}