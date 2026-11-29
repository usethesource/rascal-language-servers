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

import org.eclipse.lsp4j.DocumentHighlight;
import org.eclipse.lsp4j.DocumentHighlightKind;
import org.eclipse.lsp4j.Range;
import org.rascalmpl.util.locations.ColumnMaps;
import org.rascalmpl.vscode.lsp.util.locations.Locations;

import io.usethesource.vallang.IConstructor;
import io.usethesource.vallang.ISourceLocation;

/**
 * Convert from Rascal `Highlight` adt to LSP DocumentHighlight object.
 */
public class Highlight {
    private static final String FIELD_RANGE = "range";
    private static final String TEXT_CONSTRUCTOR = "highlightText";
    private static final String READ_CONSTRUCTOR = "highlightRead";
    private static final String WRITE_CONSTRUCTOR = "highlightWrite";

    public static DocumentHighlight toLSP(IConstructor symbol, final ColumnMaps columnMaps) {
        Range range = Locations.toRange((ISourceLocation) symbol.get(FIELD_RANGE), columnMaps);
        return new DocumentHighlight(range, constructorKind(symbol.getName()));
    }

    private static DocumentHighlightKind constructorKind(String name) {
        switch (name) {
            case TEXT_CONSTRUCTOR:  return DocumentHighlightKind.Text;
            case READ_CONSTRUCTOR:  return DocumentHighlightKind.Read;
            case WRITE_CONSTRUCTOR: return DocumentHighlightKind.Write;
            default:
                throw new IllegalArgumentException("Expected a Highlight constructor, found: " + name);
        }
    }
}
