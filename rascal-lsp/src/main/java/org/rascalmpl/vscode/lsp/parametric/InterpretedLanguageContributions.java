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
package org.rascalmpl.vscode.lsp.parametric;

import java.io.IOException;
import java.io.StringReader;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.checkerframework.checker.nullness.qual.PolyNull;
import org.rascalmpl.interpreter.Evaluator;
import org.rascalmpl.interpreter.env.ModuleEnvironment;
import org.rascalmpl.library.util.PathConfig;
import org.rascalmpl.uri.URIUtil;
import org.rascalmpl.values.IRascalValueFactory;
import org.rascalmpl.values.ValueFactoryFactory;
import org.rascalmpl.values.functions.IFunction;
import org.rascalmpl.values.parsetrees.ITree;
import org.rascalmpl.values.parsetrees.TreeAdapter;
import org.rascalmpl.vscode.lsp.BaseWorkspaceService;
import org.rascalmpl.vscode.lsp.IBaseLanguageClient;
import org.rascalmpl.vscode.lsp.IBaseTextDocumentService;
import org.rascalmpl.vscode.lsp.RascalLSPMonitor;
import org.rascalmpl.vscode.lsp.parametric.LanguageRegistry.LanguageParameter;
import org.rascalmpl.vscode.lsp.parametric.model.RascalADTs.LanguageContributions;
import org.rascalmpl.vscode.lsp.rascal.conversion.KeywordParameter;
import org.rascalmpl.vscode.lsp.util.EvaluatorUtil;
import org.rascalmpl.vscode.lsp.util.EvaluatorUtil.LSPContext;
import org.rascalmpl.vscode.lsp.util.concurrent.InterruptibleFuture;

import io.usethesource.vallang.IBool;
import io.usethesource.vallang.IConstructor;
import io.usethesource.vallang.IInteger;
import io.usethesource.vallang.IList;
import io.usethesource.vallang.ISet;
import io.usethesource.vallang.ISourceLocation;
import io.usethesource.vallang.ITuple;
import io.usethesource.vallang.IValue;
import io.usethesource.vallang.IValueFactory;
import io.usethesource.vallang.exceptions.FactTypeUseException;
import io.usethesource.vallang.io.StandardTextReader;
import io.usethesource.vallang.type.TypeFactory;
import io.usethesource.vallang.type.TypeStore;

public class InterpretedLanguageContributions implements ILanguageContributions {
    private static final IValueFactory VF = IRascalValueFactory.getInstance();
    private static final Logger logger = LogManager.getLogger(InterpretedLanguageContributions.class);

    private final ExecutorService exec;

    private final String name;
    private final String mainModule;

    private final CompletableFuture<Evaluator> eval;
    private final CompletableFuture<TypeStore> store;

    private final CompletableFuture<IFunction> parsing;
    private final CompletableFuture<@Nullable IFunction> analysis;
    private final CompletableFuture<@Nullable IFunction> build;
    private final CompletableFuture<@Nullable IFunction> documentSymbol;
    private final CompletableFuture<@Nullable IFunction> codeLens;
    private final CompletableFuture<@Nullable IFunction> inlayHint;
    private final CompletableFuture<@Nullable IFunction> execution;
    private final CompletableFuture<@Nullable IFunction> hover;
    private final CompletableFuture<@Nullable IFunction> definition;
    private final CompletableFuture<@Nullable IFunction> declaration;
    private final CompletableFuture<@Nullable IFunction> typeDefinition;
    private final CompletableFuture<@Nullable IFunction> references;
    private final CompletableFuture<@Nullable IFunction> implementation;
    private final CompletableFuture<@Nullable IFunction> codeAction;
    private final CompletableFuture<@Nullable IFunction> prepareRename;
    private final CompletableFuture<@Nullable IFunction> rename;
    private final CompletableFuture<@Nullable IFunction> didRenameFiles;
    private final CompletableFuture<@Nullable IFunction> selectionRange;
    private final CompletableFuture<@Nullable IFunction> prepareCallHierarchy;
    private final CompletableFuture<@Nullable IFunction> prepareTypeHierarchy;

    private final CompletableFuture<@Nullable IFunction> callHierarchyService;
    private final CompletableFuture<@Nullable IFunction> typeHierarchyService;
    private final CompletableFuture<@Nullable IFunction> completion;
    private final CompletableFuture<IList> completionTriggerCharacters;
    private final CompletableFuture<@Nullable IFunction> formatting;

    private final CompletableFuture<Boolean> providesAnalysis;
    private final CompletableFuture<Boolean> providesBuild;
    private final CompletableFuture<Boolean> providesDocumentSymbol;
    private final CompletableFuture<Boolean> providesCodeLens;
    private final CompletableFuture<Boolean> providesInlayHint;
    private final CompletableFuture<Boolean> providesExecution;
    private final CompletableFuture<Boolean> providesHover;
    private final CompletableFuture<Boolean> providesDefinition;
    private final CompletableFuture<Boolean> providesDeclaration;
    private final CompletableFuture<Boolean> providesTypeDefinition;
    private final CompletableFuture<Boolean> providesReferences;
    private final CompletableFuture<Boolean> providesImplementation;
    private final CompletableFuture<Boolean> providesCodeAction;
    private final CompletableFuture<Boolean> providesRename;
    private final CompletableFuture<Boolean> providesDidRenameFiles;
    private final CompletableFuture<Boolean> providesSelectionRange;
    private final CompletableFuture<Boolean> providesCallHierarchy;
    private final CompletableFuture<Boolean> providesTypeHierarchy;
    private final CompletableFuture<Boolean> providesCompletion;
    private final CompletableFuture<Boolean> providesFormatting;

    private final CompletableFuture<Boolean> specialCaseHighlighting;

    private final CompletableFuture<SummaryConfig> analyzerSummaryConfig;
    private final CompletableFuture<SummaryConfig> builderSummaryConfig;
    private final CompletableFuture<SummaryConfig> ondemandSummaryConfig;
    private final IBaseLanguageClient client;
    private final RascalLSPMonitor monitor;

    public InterpretedLanguageContributions(LanguageParameter lang, IBaseTextDocumentService docService, BaseWorkspaceService workspaceService, IBaseLanguageClient client, ExecutorService exec) {
        this.client = client;
        this.name = lang.getName();
        this.mainModule = lang.getMainModule();
        this.exec = exec;

        try {
            var pcfg = PathConfig.parse(lang.getPathConfig());
            pcfg = EvaluatorUtil.addLSPSources(pcfg, false);

            monitor = new RascalLSPMonitor(client, LogManager.getLogger(logger.getName() + "[" + lang.getName() + "]"), lang.getName() + ": ");

            this.eval = EvaluatorUtil.makeFutureEvaluator(new LSPContext(exec, docService, workspaceService, client),
                "evaluator for " + lang.getName(), monitor, pcfg, lang.getMainModule());
            var contributions = EvaluatorUtil.runEvaluator(name + ": loading contributions", eval,
                e -> loadContributions(e, lang),
                ValueFactoryFactory.getValueFactory().set(),
                exec, true, client).get();

            this.store = eval.thenApply(e -> ((ModuleEnvironment)e.getModule(mainModule)).getStore());

            this.parsing = requireFunction(contributions, LanguageContributions.PARSING);
            this.analysis = getFunctionFor(contributions, LanguageContributions.ANALYSIS);
            this.build = getFunctionFor(contributions, LanguageContributions.BUILD);
            this.documentSymbol = getFunctionFor(contributions, LanguageContributions.DOCUMENT_SYMBOL);
            this.codeLens = getFunctionFor(contributions, LanguageContributions.CODE_LENS);
            this.inlayHint = getFunctionFor(contributions, LanguageContributions.INLAY_HINT);
            this.execution = getFunctionFor(contributions, LanguageContributions.EXECUTION);
            this.hover = getFunctionFor(contributions, LanguageContributions.HOVER);
            this.definition = getFunctionFor(contributions, LanguageContributions.DEFINITION);
            this.declaration = getFunctionFor(contributions, LanguageContributions.DECLARATION);
            this.typeDefinition = getFunctionFor(contributions, LanguageContributions.TYPE_DEFINITION);
            this.references = getFunctionFor(contributions, LanguageContributions.REFERENCES);
            this.implementation = getFunctionFor(contributions, LanguageContributions.IMPLEMENTATION);
            this.codeAction = getFunctionFor(contributions, LanguageContributions.CODE_ACTION);
            this.prepareRename = getKeywordParamFunctionFor(contributions, LanguageContributions.RENAME, LanguageContributions.PREPARE_RENAME_SERVICE);
            this.rename = getFunctionFor(contributions, LanguageContributions.RENAME);
            this.didRenameFiles = getFunctionFor(contributions, LanguageContributions.DID_RENAME_FILES);
            this.selectionRange = getFunctionFor(contributions, LanguageContributions.SELECTION_RANGE);
            this.prepareCallHierarchy = getFunctionFor(contributions, LanguageContributions.CALL_HIERARCHY, 0);
            this.callHierarchyService = getFunctionFor(contributions, LanguageContributions.CALL_HIERARCHY, 1);
            this.prepareTypeHierarchy = getFunctionFor(contributions, LanguageContributions.TYPE_HIERARCHY, 0);
            this.typeHierarchyService = getFunctionFor(contributions, LanguageContributions.TYPE_HIERARCHY, 1);
            this.completion = getFunctionFor(contributions, LanguageContributions.COMPLETION);
            this.completionTriggerCharacters = getContributionParameter(contributions, LanguageContributions.COMPLETION, LanguageContributions.COMPLETION_TRIGGER_CHARACTERS, VF.list(), IList.class);
            this.formatting = getFunctionFor(contributions, LanguageContributions.FORMATTING);

            // assign boolean properties once instead of wasting futures all the time
            this.providesAnalysis = nonNull(this.analysis);
            this.providesBuild = nonNull(this.build);
            this.providesDocumentSymbol = nonNull(this.documentSymbol);
            this.providesCodeLens = nonNull(this.codeLens);
            this.providesInlayHint = nonNull(this.inlayHint);
            this.providesExecution = nonNull(this.execution);
            this.providesHover = nonNull(this.hover);
            this.providesDefinition = nonNull(this.definition);
            this.providesDeclaration = nonNull(this.declaration);
            this.providesTypeDefinition = nonNull(this.typeDefinition);
            this.providesReferences = nonNull(this.references);
            this.providesImplementation = nonNull(this.implementation);
            this.providesCodeAction = nonNull(this.codeAction);
            this.providesRename = nonNull(this.rename);
            this.providesDidRenameFiles = nonNull(this.didRenameFiles);
            this.providesSelectionRange = nonNull(this.selectionRange);
            this.providesCallHierarchy = nonNull(this.prepareCallHierarchy);
            this.providesTypeHierarchy = nonNull(this.prepareTypeHierarchy);
            this.providesCompletion = nonNull(this.completion);
            this.providesFormatting = nonNull(this.formatting);

            this.specialCaseHighlighting = getContributionParameter(contributions,
                LanguageContributions.PARSING,
                LanguageContributions.Parameters.USES_SPECIAL_CASE_HIGHLIGHTING);

            this.analyzerSummaryConfig = scheduledSummaryConfig(contributions, LanguageContributions.ANALYSIS);
            this.builderSummaryConfig = scheduledSummaryConfig(contributions, LanguageContributions.BUILD);
            this.ondemandSummaryConfig = ondemandSummaryConfig(contributions);

        } catch (IOException e1) {
            logger.catching(e1);
            throw new IllegalArgumentException(e1);
        }
    }

    private static CompletableFuture<Boolean> nonNull(CompletableFuture<?> x) {
        return x.thenApply(Objects::nonNull);
    }

    private static CompletableFuture<SummaryConfig> scheduledSummaryConfig(CompletableFuture<ISet> contributions, String summarizer) {
        return contributions.thenApply(c -> {
            var constructor = getContribution(c, summarizer);
            if (constructor != null) {
                return new SummaryConfig(
                    isTrue(constructor, LanguageContributions.Parameters.PROVIDES_HOVERS),
                    isTrue(constructor, LanguageContributions.Parameters.PROVIDES_DEFINITIONS),
                    isTrue(constructor, LanguageContributions.Parameters.PROVIDES_DECLARATIONS),
                    isTrue(constructor, LanguageContributions.Parameters.PROVIDES_TYPE_DEFINITIONS),
                    isTrue(constructor, LanguageContributions.Parameters.PROVIDES_REFERENCES),
                    isTrue(constructor, LanguageContributions.Parameters.PROVIDES_IMPLEMENTATIONS));
            } else {
                return SummaryConfig.FALSY;
            }
        });
    }

    private static CompletableFuture<SummaryConfig> ondemandSummaryConfig(CompletableFuture<ISet> contributions) {
        return contributions.thenApply(c ->
            new SummaryConfig(
                hasContribution(c, LanguageContributions.HOVER),
                hasContribution(c, LanguageContributions.DEFINITION),
                hasContribution(c, LanguageContributions.DECLARATION),
                hasContribution(c, LanguageContributions.TYPE_DEFINITION),
                hasContribution(c, LanguageContributions.REFERENCES),
                hasContribution(c, LanguageContributions.IMPLEMENTATION)));
    }

    private static @Nullable IConstructor getContribution(ISet contributions, String name) {
        return contributions
            .stream()
            .map(IConstructor.class::cast)
            .filter(cons -> cons.getConstructorType().getName().equals(name))
            .findAny()
            .orElse(null);
    }

    private static boolean hasContribution(ISet contributions, String name) {
        return getContribution(contributions, name) != null;
    }

    private static CompletableFuture<Boolean> getContributionParameter(
            CompletableFuture<ISet> contributions, String name, String parameter) {
        return getContributionParameter(contributions, name, parameter, VF.bool(false), IBool.class).thenApply(IBool::getValue);
    }

    private static <T extends IValue> CompletableFuture<@PolyNull T> getContributionParameter(CompletableFuture<ISet> contributions, String name, String parameter, @PolyNull T defaultVal, Class<T> t) {
        return contributions.thenApply(c -> {
            var contrib = getContribution(c, name);
            if (contrib != null) {
                var val = contrib.asWithKeywordParameters().getParameter(parameter);
                if (val != null) {
                    try {
                        return t.cast(val);
                    } catch (ClassCastException e) {
                        return defaultVal;
                    }
                }
            }
            return defaultVal;
        });
    }

    private static boolean isTrue(@Nullable IConstructor constructor, String parameter) {
        if (constructor == null) {
            return false;
        }
        return KeywordParameter.get(parameter, constructor.asWithKeywordParameters(), true);
    }

    private static ISet loadContributions(Evaluator eval, LanguageParameter lang) {
        return (ISet) eval.call(eval.getMonitor(), lang.getMainFunction());
    }

    @Override
    public CompletableFuture<IList> parseCodeActions(String command) {
        return store.thenApply(commandStore -> {
            try {
                var codeActionADT = commandStore.lookupAbstractDataType("CodeAction");
                if (codeActionADT == null) {
                    throw new IllegalArgumentException("CodeAction is not defined in environment");
                }
                return (IList) new StandardTextReader().read(VF, commandStore, TypeFactory.getInstance().listType(codeActionADT), new StringReader(command));
            } catch (FactTypeUseException | IOException e) {
                // this should never happen as long as the Rascal code
                // for creating errors is type-correct. So it _might_ happen
                // when running the interpreter on broken code.
                throw new IllegalArgumentException("The command could not be parsed", e);
            }
        });
    }

    @Override
    public CompletableFuture<IConstructor> parseCallHierarchyData(String data) {
        return parseAdtData("CallHierarchyData", data);
    }

    @Override
    public CompletableFuture<IConstructor> parseTypeHierarchyData(String data) {
        return parseAdtData("TypeHierarchyData", data);
    }

    /**
     * Parse data adt from string. If the string is emptyt "none()" constructor is tried.
     */
    private CompletableFuture<IConstructor> parseAdtData(String adtName, String data) {
            return store.thenApply(completionStore -> {
            try {
                var adt = completionStore.lookupAbstractDataType(adtName);
                if (adt == null) {
                    throw new IllegalArgumentException(adtName + " is not defined in environment");
                }
                if (data.isEmpty()) {
                    var none = completionStore.lookupConstructor(adt, "none", TypeFactory.getInstance().tupleEmpty());
                    if (none == null) {
                        throw new IllegalArgumentException(adtName + "::none() is not defined in environment");
                    }
                    return VF.constructor(none);
                }
                return (IConstructor) new StandardTextReader().read(VF, completionStore, adt, new StringReader(data));
            } catch (FactTypeUseException | IOException e) {
                // this should never happen as long as the Rascal code
                // for creating errors is type-correct. So it _might_ happen
                // when running the interpreter on broken code.
                throw new IllegalArgumentException(adtName + " item data could not be parsed", e);
            }
        });
    }

    private CompletableFuture<IConstructor> parseCommand(String command) {
        return store.thenApply(commandStore -> {
            try {
                var commandADT = commandStore.lookupAbstractDataType("Command");
                if (commandADT == null) {
                    throw new IllegalArgumentException("Command is not defined in environment");
                }
                return (IConstructor) new StandardTextReader().read(VF, commandStore, commandADT, new StringReader(command));
            } catch (FactTypeUseException | IOException e) {
                logger.catching(e);
                throw new IllegalArgumentException("The command could not be parsed", e);
            }
        });
    }

    private static CompletableFuture<@Nullable IConstructor> getContribution(CompletableFuture<ISet> contributions, String cons) {
        return contributions.thenApply(conts -> {
            for (IValue elem : conts) {
                IConstructor contrib = (IConstructor) elem;
                if (cons.equals(contrib.getConstructorType().getName())) {
                    return contrib;
                }
            }
            return null;
        });
    }

    private static CompletableFuture<IFunction> requireFunction(CompletableFuture<ISet> contributions, String cons) {
        return getContribution(contributions, cons).thenApply(con -> {
            if (con == null) {
                throw new IllegalStateException("Missing required contribution: "+ cons);
            }
            return (IFunction)con.get(0);
        });
    }

    private static CompletableFuture<@Nullable IFunction> getFunctionFor(CompletableFuture<ISet> contributions, String cons) {
        return getFunctionFor(contributions, cons, 0);
    }

    private static CompletableFuture<@Nullable IFunction> getFunctionFor(CompletableFuture<ISet> contributions, String cons, int argumentPos) {
        return getContribution(contributions, cons).thenApply(contribution -> contribution != null ? (IFunction) contribution.get(argumentPos) : null);
    }

    private static CompletableFuture<@Nullable IFunction> getKeywordParamFunctionFor(CompletableFuture<ISet> contributions, String cons, String kwParam) {
        return getContribution(contributions, cons).thenApply(contribution ->
            contribution != null ? (IFunction) contribution.asWithKeywordParameters().getParameter(kwParam) : null
        );
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public CompletableFuture<ITree> parsing(ISourceLocation loc, String input) {
        debug(LanguageContributions.PARSING, loc, input);
        return parsing.thenApplyAsync(p -> p.call(VF.string(input), loc), exec);
    }

    @Override
    public InterruptibleFuture<IList> documentSymbol(ITree input) {
        debug(LanguageContributions.DOCUMENT_SYMBOL, TreeAdapter.getLocation(input));
        return execFunction(LanguageContributions.DOCUMENT_SYMBOL, documentSymbol, VF.list(), input);
    }

    @Override
    public InterruptibleFuture<IConstructor> analysis(ISourceLocation src, ITree input) {
        debug(LanguageContributions.ANALYSIS, src);
        return execFunction(LanguageContributions.ANALYSIS, analysis, EmptySummary.newInstance(src), src, input);
    }

    @Override
    public InterruptibleFuture<IConstructor> build(ISourceLocation src, ITree input) {
        debug(LanguageContributions.BUILD, src);
        return execFunction(LanguageContributions.BUILD, build, EmptySummary.newInstance(src), src, input);
    }

    @Override
    public InterruptibleFuture<IList> codeLens(ITree input) {
        debug(LanguageContributions.CODE_LENS, TreeAdapter.getLocation(input));
        return execFunction(LanguageContributions.CODE_LENS, codeLens, VF.list(), input);
    }

    @Override
    public InterruptibleFuture<IList> inlayHint(ITree input) {
        debug(LanguageContributions.INLAY_HINT, TreeAdapter.getLocation(input));
        return execFunction(LanguageContributions.INLAY_HINT, inlayHint, VF.list(), input);
    }

    @Override
    public InterruptibleFuture<ISourceLocation> prepareRename(IList focus) {
        debug(LanguageContributions.PREPARE_RENAME_SERVICE, focus.isEmpty() ? "" : focus.get(0));
        return execFunction(LanguageContributions.PREPARE_RENAME_SERVICE, prepareRename, URIUtil.unknownLocation(), focus);
    }

    @Override
    public InterruptibleFuture<ITuple> rename(IList focus, String newName) {
        debug(LanguageContributions.RENAME_SERVICE, newName, focus.isEmpty() ? "" : focus.get(0));
        return execFunction(LanguageContributions.RENAME_SERVICE, rename, VF.tuple(VF.list(), VF.set()), focus, VF.string(newName));
    }

    @Override
    public InterruptibleFuture<ITuple> didRenameFiles(IList fileRenames) {
        debug(LanguageContributions.DID_RENAME_FILES, fileRenames);
        return execFunction(LanguageContributions.DID_RENAME_FILES, didRenameFiles, VF.tuple(VF.list(), VF.set()), fileRenames);
    }

    @Override
    public InterruptibleFuture<ISet> hover(IList focus) {
        debug(LanguageContributions.HOVER, focus.length());
        return execFunction(LanguageContributions.HOVER, hover, VF.set(), focus);
    }

    @Override
    public InterruptibleFuture<ISet> definition(IList focus) {
        debug(LanguageContributions.DEFINITION, focus.length());
        return execFunction(LanguageContributions.DEFINITION, definition, VF.set(), focus);
    }

    @Override
    public InterruptibleFuture<ISet> declaration(IList focus) {
        debug(LanguageContributions.DECLARATION, focus.length());
        return execFunction(LanguageContributions.DECLARATION, declaration, VF.set(), focus);
    }

    @Override
    public InterruptibleFuture<ISet> typeDefinition(IList focus) {
        debug(LanguageContributions.TYPE_DEFINITION, focus.length());
        return execFunction(LanguageContributions.TYPE_DEFINITION, typeDefinition, VF.set(), focus);
    }

    @Override
    public InterruptibleFuture<ISet> implementation(IList focus) {
        debug(LanguageContributions.IMPLEMENTATION, focus.length());
        return execFunction(LanguageContributions.IMPLEMENTATION, implementation, VF.set(), focus);
    }

    @Override
    public InterruptibleFuture<ISet> references(IList focus) {
        debug(LanguageContributions.REFERENCES, focus.length());
        return execFunction(LanguageContributions.REFERENCES, references, VF.set(), focus);
    }

    @Override
    public InterruptibleFuture<IList> codeAction(IList focus) {
        debug(LanguageContributions.CODE_ACTION, focus.length());
        return execFunction(LanguageContributions.CODE_ACTION, codeAction, VF.list(), focus);
    }

    @Override
    public InterruptibleFuture<IList> selectionRange(IList focus) {
        debug(LanguageContributions.SELECTION_RANGE, focus.length());
        return execFunction(LanguageContributions.SELECTION_RANGE, selectionRange, VF.list(), focus);
    }

    @Override
    public InterruptibleFuture<IList> prepareCallHierarchy(IList focus) {
        debug(LanguageContributions.CALL_HIERARCHY, "prepare", focus.length());
        return execFunction(LanguageContributions.CALL_HIERARCHY, prepareCallHierarchy, VF.list(), focus);
    }

    @Override
    public InterruptibleFuture<IList> incomingOutgoingCalls(IConstructor hierarchyItem, IConstructor direction) {
        debug(LanguageContributions.CALL_HIERARCHY, hierarchyItem.has("name") ? hierarchyItem.get("name") : "?", direction.getName());
        return execFunction(LanguageContributions.CALL_HIERARCHY, callHierarchyService, VF.list(), hierarchyItem, direction);
    }

    @Override
    public InterruptibleFuture<IList> prepareTypeHierarchy(IList focus) {
        debug(LanguageContributions.TYPE_HIERARCHY, "prepare", focus.length());
        return execFunction(LanguageContributions.TYPE_HIERARCHY, prepareTypeHierarchy, VF.list(), focus);
    }

    @Override
    public InterruptibleFuture<IList> superSubTypes(IConstructor hierarchyItem, IConstructor direction) {
        debug(LanguageContributions.TYPE_HIERARCHY, hierarchyItem.has("name") ? hierarchyItem.get("name") : "?", direction.getName());
        return execFunction(LanguageContributions.TYPE_HIERARCHY, typeHierarchyService, VF.list(), hierarchyItem, direction);
    }

    @Override
    public InterruptibleFuture<IList> completion(IList focus, IInteger cursorOffset, IConstructor trigger) {
        debug(LanguageContributions.COMPLETION, focus.length());
        return execFunction(LanguageContributions.COMPLETION, completion, VF.list(), focus, cursorOffset, trigger);
    }

    @Override
    public CompletableFuture<IList> completionTriggerCharacters() {
        return completionTriggerCharacters;
    }

    @Override
    public InterruptibleFuture<IList> formatting(IList focus, IConstructor formattingOptions) {
        debug(LanguageContributions.FORMATTING, focus.size(), formattingOptions);
        return execFunction(LanguageContributions.FORMATTING, formatting, VF.list(), focus, formattingOptions);
    }

    private void debug(String name, Object param) {
        logger.debug("{}({})", name, param);
    }

    private void debug(String name, Object param1, Object param2) {
        logger.debug("{}({},{})", name, param1, param2);
    }

    @Override
    public CompletableFuture<Boolean> providesDefinition() {
        return providesDefinition;
    }

    @Override
    public CompletableFuture<Boolean> providesDeclaration() {
        return providesDeclaration;
    }

    @Override
    public CompletableFuture<Boolean> providesTypeDefinition() {
        return providesTypeDefinition;
    }

    @Override
    public CompletableFuture<Boolean> providesReferences() {
        return providesReferences;
    }

    @Override
    public CompletableFuture<Boolean> providesImplementation() {
        return providesImplementation;
    }

    @Override
    public CompletableFuture<Boolean> providesHover() {
        return providesHover;
    }

    @Override
    public CompletableFuture<Boolean> providesExecution() {
        return providesExecution;
    }

    @Override
    public CompletableFuture<Boolean> providesInlayHint() {
        return providesInlayHint;
    }

    @Override
    public CompletableFuture<Boolean> providesRename() {
        return providesRename;
    }

    @Override
    public CompletableFuture<Boolean> providesDidRenameFiles() {
        return providesDidRenameFiles;
    }

    @Override
    public CompletableFuture<Boolean> providesCodeLens() {
        return providesCodeLens;
    }

    @Override
    public CompletableFuture<Boolean> providesDocumentSymbol() {
        return providesDocumentSymbol;
    }

    @Override
    public CompletableFuture<Boolean> providesCodeAction() {
        return providesCodeAction;
    }

    @Override
    public CompletableFuture<Boolean> providesSelectionRange() {
        return providesSelectionRange;
    }

    @Override
    public CompletableFuture<Boolean> providesCallHierarchy() {
        return providesCallHierarchy;
    }

    @Override
    public CompletableFuture<Boolean> providesTypeHierarchy() {
        return providesTypeHierarchy;
    }

    @Override
    public CompletableFuture<Boolean> providesCompletion() {
        return providesCompletion;
    }

    public CompletableFuture<Boolean> providesFormatting() {
        return providesFormatting;
    }

    @Override
    public CompletableFuture<Boolean> providesAnalysis() {
        return providesAnalysis;
    }

    @Override
    public CompletableFuture<Boolean> providesBuild() {
        return providesBuild;
    }

    @Override
    public CompletableFuture<Boolean> specialCaseHighlighting() {
        return specialCaseHighlighting;
    }

    @Override
    public CompletableFuture<SummaryConfig> getAnalyzerSummaryConfig() {
        return analyzerSummaryConfig;
    }

    @Override
    public CompletableFuture<SummaryConfig> getBuilderSummaryConfig() {
        return builderSummaryConfig;
    }

    @Override
    public CompletableFuture<SummaryConfig> getOndemandSummaryConfig() {
        return ondemandSummaryConfig;
    }

    @Override
    public InterruptibleFuture<IValue> execution(String command) {
        logger.debug("executeCommand({}...) (full command value in TRACE level)", () -> command.substring(0, Math.min(10, command.length())));
        logger.trace("Full command: {}", command);

        return InterruptibleFuture.flatten(parseCommand(command).thenCombine(
            execution,
            (cons, func) -> {

                if (func == null) {
                    logger.warn("Command is being executed without a registered command executor; for language {}", name);
                    throw new IllegalStateException("No command executor registered for " + name);

                }

                return EvaluatorUtil.runEvaluator(
                    "executeCommand",
                    eval,
                    ev -> func.call(cons),
                    VF.bool(false),
                    exec,
                    true,
                    client
                );
            }
        ), exec);
    }

    private <T extends @NonNull Object> InterruptibleFuture<T> execFunction(String name, CompletableFuture<@Nullable IFunction> target, T defaultResult, IValue... args) {
        if (target == null) {
            return InterruptibleFuture.completedFuture(defaultResult, exec);
        }
        return InterruptibleFuture.flatten(target.thenApply(
            s -> {
                if (s == null) {
                    return InterruptibleFuture.completedFuture(defaultResult, exec);
                }

                return EvaluatorUtil.runEvaluator(name, eval, e -> s.call(args), defaultResult, exec, true, client);
            }),
            exec);
    }

    @Override
    public void cancelProgress(String progressId) {
        monitor.cancelProgress(progressId);
    }
}
