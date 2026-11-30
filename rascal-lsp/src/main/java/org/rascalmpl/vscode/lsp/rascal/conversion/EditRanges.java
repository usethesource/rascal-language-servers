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

import java.util.ArrayList;
import java.util.List;

import org.eclipse.lsp4j.LinkedEditingRanges;
import org.eclipse.lsp4j.Range;
import org.rascalmpl.util.locations.ColumnMaps;
import org.rascalmpl.values.IRascalValueFactory;
import org.rascalmpl.vscode.lsp.util.locations.Locations;

import io.usethesource.vallang.IConstructor;
import io.usethesource.vallang.IList;
import io.usethesource.vallang.ISourceLocation;
import io.usethesource.vallang.IString;
import io.usethesource.vallang.IValueFactory;
import io.usethesource.vallang.type.Type;
import io.usethesource.vallang.type.TypeFactory;
import io.usethesource.vallang.type.TypeStore;

public class EditRanges {
    private static final String ADT_EDIT_RANGES = "EditRanges";
    private static final String CONS_EDIT_RANGES = "editRanges";
    private static final String FIELD_RANGES = "ranges";
    private static final String FIELD_WORD_PATTERN = "wordPattern";

    public static IConstructor empty() {
        IValueFactory vf = IRascalValueFactory.getInstance(); // or ValueFactoryFactory.getValueFactory()
        TypeFactory tf = TypeFactory.getInstance();
        TypeStore store = new TypeStore();

        Type editingRangesAdt = tf.abstractDataType(store, ADT_EDIT_RANGES);
        Type editingRangesCons = tf.constructor(store, editingRangesAdt, CONS_EDIT_RANGES,
                tf.listType(tf.sourceLocationType()), FIELD_RANGES,
                tf.stringType(), FIELD_WORD_PATTERN);

        return vf.constructor(editingRangesCons,
                vf.list(), // empty list of locs
                vf.string("")); // empty word pattern
    }

    public static LinkedEditingRanges toLSP(IConstructor editingRange, final ColumnMaps columnMaps) {
        String wordPattern = ((IString) editingRange.get(FIELD_WORD_PATTERN)).getValue();

        List<Range> ranges = new ArrayList<>();
        for (var loc : (IList) editingRange.get(FIELD_RANGES)) {
            ranges.add(Locations.toRange((ISourceLocation) loc, columnMaps));
        }

        return new LinkedEditingRanges(ranges, wordPattern);
    }

}
