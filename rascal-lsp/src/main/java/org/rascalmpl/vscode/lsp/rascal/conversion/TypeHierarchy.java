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

import java.util.List;
import java.util.concurrent.Executor;

import org.checkerframework.checker.nullness.qual.Nullable;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.SymbolTag;
import org.eclipse.lsp4j.TypeHierarchyItem;

import io.usethesource.vallang.IConstructor;

/**
 * Converts type hierarchy items from Rascal to LSP and vice versa.
 *
 * LSP requires and produces {@link TypeHierarchyItem} and {@link TypeHierarchyItem.Direction}.
 * In Rascal, those are modeled as {@link IConstructor}, possibly with keyword fields.
 * This class serves to convert one to the other.
 */
public class TypeHierarchy extends HierarchyBase<TypeHierarchyItem> {
    public TypeHierarchy(Executor exec) {
        super(exec, "TypeDirection", "supertype", "subtype", "TypeHierarchyItem", "typeHierarchyItem");
    }

    @Override
    TypeHierarchyItem createItem(String name, SymbolKind kind, String uri, Range range, Range selectionRange, List<SymbolTag> tags, @Nullable String detail, @Nullable Object data) {
        var item = new TypeHierarchyItem(name, kind, uri, range, selectionRange);
        item.setTags(tags);
        if (detail != null) {
            item.setDetail(detail);
        }
        if (data != null) {
            item.setData(data);
        }
        return item;
    }

    @Override
    String getName(TypeHierarchyItem item) {
        return item.getName();
    }

    @Override
    SymbolKind getKind(TypeHierarchyItem item) {
        return item.getKind();
    }

    @Override
    Object getData(TypeHierarchyItem item) {
        return item.getData();
    }

    @Override
    List<SymbolTag> getTags(TypeHierarchyItem item) {
        return item.getTags();
    }

    @Override
    String getDetail(TypeHierarchyItem item) {
        return item.getDetail();
    }

    @Override
    String getUri(TypeHierarchyItem item) {
        return item.getUri();
    }

    @Override
    Range getRange(TypeHierarchyItem item) {
        return item.getRange();
    }

    @Override
    Range getSelectionRange(TypeHierarchyItem item) {
        return item.getSelectionRange();
    }
}
