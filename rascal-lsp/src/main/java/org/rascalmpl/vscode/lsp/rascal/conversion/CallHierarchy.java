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

import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.eclipse.lsp4j.CallHierarchyItem;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.SymbolTag;

import io.usethesource.vallang.IConstructor;

/**
 * Converts call hierarchy items from Rascal to LSP and vice versa.
 *
 * LSP requires and produces {@link CallHierarchyItem} objects.
 * In Rascal, those are modeled as {@link IConstructor}, possibly with keyword fields.
 * This class serves to convert one to the other.
 */
public class CallHierarchy extends HierarchyBase<CallHierarchyItem> {
    public static Direction INCOMING = Direction.UP;
    public static Direction OUTGOING = Direction.DOWN;

    public CallHierarchy(Executor exec) {
        super(exec, "CallDirection", "incoming", "outgoing", "CallHierarchyItem", "callHierarchyItem");
    }

    @Override
    CallHierarchyItem createItem(String name, SymbolKind kind, String uri, Range range, Range selectionRange, List<SymbolTag> tags, @Nullable String detail, @Nullable Object data) {
        var item = new CallHierarchyItem(name, kind, uri, range, selectionRange);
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
    String getName(CallHierarchyItem item) {
        return item.getName();
    }

    @Override
    SymbolKind getKind(CallHierarchyItem item) {
        return item.getKind();
    }

    @Override
    Object getData(CallHierarchyItem item) {
        return item.getData();
    }

    @Override
    List<SymbolTag> getTags(CallHierarchyItem item) {
        return item.getTags();
    }

    @Override
    String getDetail(CallHierarchyItem item) {
        return item.getDetail();
    }

    @Override
    String getUri(CallHierarchyItem item) {
        return item.getUri();
    }

    @Override
    Range getRange(CallHierarchyItem item) {
        return item.getRange();
    }

    @Override
    Range getSelectionRange(CallHierarchyItem item) {
        return item.getSelectionRange();
    }
}
