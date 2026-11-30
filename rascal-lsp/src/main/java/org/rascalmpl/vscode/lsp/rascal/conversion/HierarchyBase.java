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

import com.google.gson.JsonPrimitive;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.checkerframework.checker.nullness.qual.Nullable;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.SymbolTag;
import org.rascalmpl.util.locations.ColumnMaps;
import org.rascalmpl.values.IRascalValueFactory;
import org.rascalmpl.vscode.lsp.parametric.model.RascalADTs.HierarchyFields;
import org.rascalmpl.vscode.lsp.util.concurrent.CompletableFutureUtils;
import org.rascalmpl.vscode.lsp.util.locations.Locations;

import io.usethesource.vallang.IConstructor;
import io.usethesource.vallang.ISet;
import io.usethesource.vallang.ISourceLocation;
import io.usethesource.vallang.IString;
import io.usethesource.vallang.IValue;
import io.usethesource.vallang.type.Type;
import io.usethesource.vallang.type.TypeFactory;
import io.usethesource.vallang.type.TypeStore;

/**
 * Base class for converting call and type hierarchy items from and to LSP.
 */
public abstract class HierarchyBase<I> {
    public enum Direction {
        UP, DOWN
    }

    private static final IRascalValueFactory VF = IRascalValueFactory.getInstance();
    private static final TypeFactory TF = TypeFactory.getInstance();

    private final IConstructor up;
    private final IConstructor down;
    private final IConstructor none;
    private final Type hierarchyItemCons;
    private final Executor exec;

    protected HierarchyBase(Executor exec, String directionAdtName, String upCons, String downCons, String hierarchyAdtName, String hierarchyCons, String dataAdtName) {
        var store = new TypeStore();
        Type directionAdt = TF.abstractDataType(store, directionAdtName);
        this.up = VF.constructor(TF.constructor(store, directionAdt, upCons));
        this.down = VF.constructor(TF.constructor(store, directionAdt, downCons));
        var hierarchyItemAdt = TF.abstractDataType(store, hierarchyAdtName);
        this.hierarchyItemCons = TF.constructor(store, hierarchyItemAdt, hierarchyCons,
            TF.stringType(), HierarchyFields.NAME,
            DocumentSymbols.getSymbolKindType(), HierarchyFields.KIND,
            TF.sourceLocationType(), HierarchyFields.DEFINITION,
            TF.sourceLocationType(), HierarchyFields.SELECTION
        );
        this.exec = exec;

        Type dataAdt = TF.abstractDataType(store, dataAdtName);
        this.none = VF.constructor(TF.constructor(store, dataAdt, "none"));
    }

    abstract I createItem(String name, SymbolKind kind, String uri, Range range, Range selectionRange, List<SymbolTag> tags, String detail, @Nullable Object data);

    abstract String getName(I item);

    abstract SymbolKind getKind(I item);

    abstract Object getData(I item);

    abstract List<SymbolTag> getTags(I item);

    abstract String getDetail(I item);

    abstract String getUri(I item);

    abstract Range getRange(I item);

    abstract Range getSelectionRange(I item);

    public IConstructor direction(Direction dir) {
        switch (dir) {
            case UP: return this.up;
            case DOWN: return this.down;
            default: throw new IllegalArgumentException("Unknown call direction: " + dir.name().toLowerCase());
        }
    }

    public I toLSP(IConstructor cons, ColumnMaps columns) {
        String name = ((IString) cons.get(HierarchyFields.NAME)).getValue();
        SymbolKind kind = DocumentSymbols.symbolKindToLSP((IConstructor) cons.get(HierarchyFields.KIND));
        var def = (ISourceLocation) cons.get(HierarchyFields.DEFINITION);
        Range definitionRange = Locations.toRange(def, columns);
        var selection = (ISourceLocation) cons.get(HierarchyFields.SELECTION);
        Range selectionRange = Locations.toRange(selection, columns);

        var kws = cons.asWithKeywordParameters();
        String uri = Locations.toUri(def.top()).toString();
        List<SymbolTag> tags = KeywordParameter.get(ISet.class, HierarchyFields.TAGS, kws, Collections.emptyList(), DocumentSymbols::symbolTagToLSP, Collectors.toList());
        String detail = KeywordParameter.get(HierarchyFields.DETAIL, kws, "");
        Object data = KeywordParameter.get(HierarchyFields.DATA, kws, this.none, this::serializeData);
        return createItem(name, kind, uri, definitionRange, selectionRange, tags, detail, data);
    }

    /**
     * Serializes the call hierarchy item data field as a {@link String}.
     * The deserialization counterpart is {@link org.rascalmpl.vscode.lsp.parametric.ILanguageContributions#parseCallHierarchyData}
     * or {@link org.rascalmpl.vscode.lsp.parametric.ILanguageContributions#parseTypeHierarchyData} respectively.
     */
    private String serializeData(IConstructor data) {
        return data.toString();
    }

    public CompletableFuture<IConstructor> toRascal(I item, Function<String, CompletableFuture<IConstructor>> dataParser, ColumnMaps columns) {
        CompletableFuture<Optional<IConstructor>> parseData = getData(item) != null
            ? dataParser.apply(((JsonPrimitive) getData(item)).getAsString()).thenApply(Optional::of)
            : CompletableFutureUtils.completedFuture(Optional.empty(), exec);

        return parseData.thenApply(data -> {
            var kwArgs = new HashMap<String, IValue>();

            var tags = getTags(item);
            if (tags != null) {
                kwArgs.put(HierarchyFields.TAGS, DocumentSymbols.symbolTagsToRascal(tags));
            }

            var detail = getDetail(item);
            if (detail != null) {
                kwArgs.put(HierarchyFields.DETAIL, VF.string(detail));
            }

            data.ifPresent(dt -> kwArgs.put(HierarchyFields.DATA, dt));

            var loc = Locations.toLoc(getUri(item));
            return VF.constructor(hierarchyItemCons, new IValue[] {
                VF.string(getName(item)),
                DocumentSymbols.symbolKindToRascal(getKind(item)),
                Locations.setRange(loc, getRange(item), columns),
                Locations.setRange(loc, getSelectionRange(item), columns)
            }, kwArgs);
        });
    }
}
