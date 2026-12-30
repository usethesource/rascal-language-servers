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

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.checkerframework.checker.nullness.qual.MonotonicNonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.eclipse.lsp4j.ApplyWorkspaceEditParams;
import org.eclipse.lsp4j.CallHierarchyIncomingCall;
import org.eclipse.lsp4j.CallHierarchyIncomingCallsParams;
import org.eclipse.lsp4j.CallHierarchyItem;
import org.eclipse.lsp4j.CallHierarchyOutgoingCall;
import org.eclipse.lsp4j.CallHierarchyOutgoingCallsParams;
import org.eclipse.lsp4j.CallHierarchyPrepareParams;
import org.eclipse.lsp4j.ClientCapabilities;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.CodeActionParams;
import org.eclipse.lsp4j.CodeLens;
import org.eclipse.lsp4j.CodeLensParams;
import org.eclipse.lsp4j.Color;
import org.eclipse.lsp4j.ColorInformation;
import org.eclipse.lsp4j.ColorPresentation;
import org.eclipse.lsp4j.ColorPresentationParams;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.CreateFilesParams;
import org.eclipse.lsp4j.DeclarationParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.DeleteFilesParams;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.DocumentColorParams;
import org.eclipse.lsp4j.DocumentFormattingParams;
import org.eclipse.lsp4j.DocumentRangeFormattingParams;
import org.eclipse.lsp4j.DocumentRangesFormattingParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.FileDelete;
import org.eclipse.lsp4j.FileRename;
import org.eclipse.lsp4j.FoldingRange;
import org.eclipse.lsp4j.FoldingRangeRequestParams;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.HoverParams;
import org.eclipse.lsp4j.ImplementationParams;
import org.eclipse.lsp4j.InlayHint;
import org.eclipse.lsp4j.InlayHintKind;
import org.eclipse.lsp4j.InlayHintParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.LocationLink;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.MessageType;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PrepareRenameDefaultBehavior;
import org.eclipse.lsp4j.PrepareRenameParams;
import org.eclipse.lsp4j.PrepareRenameResult;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.RenameFilesParams;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.SelectionRange;
import org.eclipse.lsp4j.SelectionRangeParams;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensDelta;
import org.eclipse.lsp4j.SemanticTokensDeltaParams;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.SemanticTokensRangeParams;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.TypeDefinitionParams;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.Either3;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageClientAware;
import org.rascalmpl.uri.URIResolverRegistry;
import org.rascalmpl.uri.URIUtil;
import org.rascalmpl.values.IRascalValueFactory;
import org.rascalmpl.values.parsetrees.ITree;
import org.rascalmpl.values.parsetrees.TreeAdapter;
import org.rascalmpl.vscode.lsp.BaseWorkspaceService;
import org.rascalmpl.vscode.lsp.IBaseLanguageClient;
import org.rascalmpl.vscode.lsp.IBaseTextDocumentService;
import org.rascalmpl.vscode.lsp.TextDocumentState;
import org.rascalmpl.vscode.lsp.TextDocumentStateManager;
import org.rascalmpl.vscode.lsp.model.DiagnosticsReporter;
import org.rascalmpl.vscode.lsp.parametric.LanguageRegistry.DedicatedLanguageParameter;
import org.rascalmpl.vscode.lsp.parametric.LanguageRegistry.LanguageParameter;
import org.rascalmpl.vscode.lsp.parametric.capabilities.CapabilityRegistration;
import org.rascalmpl.vscode.lsp.parametric.capabilities.DynamicServerCapabilities;
import org.rascalmpl.vscode.lsp.parametric.capabilities.ICapabilityParams;
import org.rascalmpl.vscode.lsp.parametric.model.ParametricFileFacts;
import org.rascalmpl.vscode.lsp.parametric.model.ParametricSummary;
import org.rascalmpl.vscode.lsp.parametric.model.ParametricSummary.SummaryLookup;
import org.rascalmpl.vscode.lsp.rascal.conversion.CallHierarchy;
import org.rascalmpl.vscode.lsp.rascal.conversion.CodeActions;
import org.rascalmpl.vscode.lsp.rascal.conversion.Completion;
import org.rascalmpl.vscode.lsp.rascal.conversion.DocumentChanges;
import org.rascalmpl.vscode.lsp.rascal.conversion.DocumentColor;
import org.rascalmpl.vscode.lsp.rascal.conversion.DocumentSymbols;
import org.rascalmpl.vscode.lsp.rascal.conversion.FoldingRanges;
import org.rascalmpl.vscode.lsp.rascal.conversion.KeywordParameter;
import org.rascalmpl.vscode.lsp.rascal.conversion.Message;
import org.rascalmpl.vscode.lsp.rascal.conversion.SelectionRanges;
import org.rascalmpl.vscode.lsp.rascal.conversion.SemanticTokenizer;
import org.rascalmpl.vscode.lsp.rascal.jsonrpc.CheckProjectRequest;
import org.rascalmpl.vscode.lsp.uri.LSPOpenFileRedirector;
import org.rascalmpl.vscode.lsp.util.FormattingOptionsTool;
import org.rascalmpl.vscode.lsp.util.Maps;
import org.rascalmpl.vscode.lsp.util.Versioned;
import org.rascalmpl.vscode.lsp.util.concurrent.CompletableFutureUtils;
import org.rascalmpl.vscode.lsp.util.concurrent.InterruptibleFuture;
import org.rascalmpl.vscode.lsp.util.locations.Locations;
import org.rascalmpl.vscode.lsp.util.locations.impl.TreeSearch;

import io.usethesource.vallang.IConstructor;
import io.usethesource.vallang.IList;
import io.usethesource.vallang.ISet;
import io.usethesource.vallang.ISourceLocation;
import io.usethesource.vallang.IString;
import io.usethesource.vallang.ITuple;
import io.usethesource.vallang.IValue;
import io.usethesource.vallang.IValueFactory;
import io.usethesource.vallang.exceptions.FactParseError;
import io.usethesource.vallang.type.Type;
import io.usethesource.vallang.type.TypeFactory;
import io.usethesource.vallang.type.TypeStore;

public class ParametricTextDocumentService extends TextDocumentStateManager implements IBaseTextDocumentService, LanguageClientAware {
    private static final IValueFactory VF = IRascalValueFactory.getInstance();
    private static final Logger logger = LogManager.getLogger(ParametricTextDocumentService.class);

    private final ExecutorService exec;

    public static final String LANGUAGE_ID = "parametric-rascalmpl";

    private final String dedicatedLanguageName;
    private final SemanticTokenizer tokenizer = new SemanticTokenizer();
    private final Set<String> extensionLessSchemes = new CopyOnWriteArraySet<>();
    /** Exit the server when the last language is unregistered */
    private final boolean exitWhenEmpty;

    private @MonotonicNonNull LanguageClient client;
    private @MonotonicNonNull BaseWorkspaceService workspaceService;
    private @MonotonicNonNull CapabilityRegistration dynamicCapabilities;

    /** extension to language */
    private final Map<String, String> registeredExtensions = new ConcurrentHashMap<>();
    /** language to facts */
    private final Map<String, ParametricFileFacts> facts = new ConcurrentHashMap<>();
    /** language to contribution */
    private final Map<String, LanguageContributionsMultiplexer> contributions = new ConcurrentHashMap<>();

    private final @Nullable LanguageParameter dedicatedLanguage;

    // Create "renamed" constructor of "FileSystemChange" so we can build a list of DocumentEdit objects for didRenameFiles
    private final TypeStore typeStore = new TypeStore();
    private final TypeFactory tf = TypeFactory.getInstance();
    private final Type renamedConstructor = tf.constructor(typeStore,
            tf.abstractDataType(typeStore, "FileSystemChange"), "renamed", tf.sourceLocationType(), "from",
            tf.sourceLocationType(), "to");

    public ParametricTextDocumentService(ExecutorService exec, @Nullable DedicatedLanguageParameter dedicatedLanguage, boolean exitWhenEmpty) {
        super(dedicatedLanguage == null ? LANGUAGE_ID : dedicatedLanguage.getId());

        this.exec = exec;
        this.exitWhenEmpty = exitWhenEmpty;

        if (dedicatedLanguage == null) {
            this.dedicatedLanguageName = "";
            this.dedicatedLanguage = null;
        }
        else {
            this.dedicatedLanguageName = dedicatedLanguage.getName();
            this.dedicatedLanguage = dedicatedLanguage;
        }
        LSPOpenFileRedirector.getInstance().registerTextDocumentService(this);
    }

    private CapabilityRegistration availableCapabilities() {
        if (dynamicCapabilities == null) {
            throw new IllegalStateException("Dynamic capabilities are `null` - the document service did not yet connect to a client.");
        }
        return dynamicCapabilities;
    }

    @Override
    public void initializeServerCapabilities(ClientCapabilities clientCapabilities, final ServerCapabilities result) {
        // Since the initialize request is the very first request after connecting, we can initialize the capabilities here
        // https://microsoft.github.io/language-server-protocol/specifications/lsp/3.17/specification/#initialize
        dynamicCapabilities = initializeDynamicServerCapabilities(availableClient(), getLanguageId(), dedicatedLanguageName, exec, clientCapabilities, result);
        initializeStaticServerCapabilities(result);
    }

    public static CapabilityRegistration initializeDynamicServerCapabilities(LanguageClient client, String languageId, String dedicatedLanguageName, ExecutorService exec, ClientCapabilities clientCapabilities, ServerCapabilities result) {
        var dynamicCapabilities = new CapabilityRegistration(languageId, client, exec, clientCapabilities, DynamicServerCapabilities.parametric(getRascalMetaCommandName(dedicatedLanguageName)));
        dynamicCapabilities.registerStaticCapabilities(result);
        return dynamicCapabilities;
    }

    public static void initializeStaticServerCapabilities(final ServerCapabilities result) {
        result.setTextDocumentSync(TextDocumentSyncKind.Full);
    }

    private static String getRascalMetaCommandName(@Nullable String dedicatedLanguageName) {
        // if we run in dedicated mode, we prefix the commands with our language name
        // to avoid ambiguity with other dedicated languages and the generic rascal plugin
        if (dedicatedLanguageName != null && !dedicatedLanguageName.isEmpty()) {
            return BaseWorkspaceService.RASCAL_META_COMMAND + "-" + dedicatedLanguageName;
        }
        return BaseWorkspaceService.RASCAL_META_COMMAND;
    }

    private BaseWorkspaceService availableWorkspaceService() {
        if (workspaceService == null) {
            throw new IllegalStateException("Workspace Service has not been paired");
        }
        return workspaceService;
    }

    @Override
    public void pair(BaseWorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    private LanguageClient availableClient() {
        if (client == null) {
            throw new IllegalStateException("Language Client has not been connected yet");
        }
        return client;
    }

    @Override
    public void connect(LanguageClient client) {
        this.client = client;
        facts.values().forEach(v -> v.setClient(client));
    }

    @Override
    public void initialized() {
        if (dedicatedLanguage != null) {
            // if there was one scheduled, we now start it up, since the connection has been made
            // and the client and capabilities are initialized
            this.registerLanguage(dedicatedLanguage);
        }
    }

    @Override
    protected DiagnosticsReporter getDiagnosticsReporter(ISourceLocation file) {
        return facts(file);
    }

    // LSP interface methods

    @Override
    public void didOpen(DidOpenTextDocumentParams params) {
        var timestamp = System.currentTimeMillis();
        logger.debug("Did Open file: {}", params.getTextDocument());
        TextDocumentState file = open(params.getTextDocument(), timestamp);
        handleParsingErrors(file, file.getCurrentDiagnosticsAsync());
        triggerAnalyzer(file, NORMAL_DEBOUNCE);

        // Discover capabilities
        discoverExtensionLessScheme(URIUtil.assumeCorrect(params.getTextDocument().getUri()));
    }

    /**
     * Captures extensions-less schemes and updates dynamic capabilities to apply to them.
     * @param uri A URI that should be associated with the parametric server.
     */
    private void discoverExtensionLessScheme(URI uri) {
        var ext = URIUtil.getExtension(Locations.toLoc(uri));
        // We want the original scheme, not the one possibly modified when converting URI -> loc
        if (ext.equals("") && extensionLessSchemes.add(uri.getScheme().toLowerCase())) {
            // Should be called from the main, single-threaded request pool
            updateCapabilities();
        }
    }

    @Override
    public void didChange(DidChangeTextDocumentParams params) {
        var timestamp = System.currentTimeMillis();
        logger.debug("Did Change file: {}", params.getTextDocument().getUri());
        var state = updateContents(params, timestamp);
        triggerAnalyzer(state, NORMAL_DEBOUNCE);
    }

    @Override
    public void didSave(DidSaveTextDocumentParams params) {
        logger.debug("Did Save file: {}", params.getTextDocument());
        // on save we don't get new file contents, that already came in via didChange
        // but we do trigger the builder on save (if a builder exists)
        triggerBuilder(params.getTextDocument());
    }

    @Override
    public void didClose(DidCloseTextDocumentParams params) {
        logger.debug("Did Close file: {}", params.getTextDocument());
        var loc = Locations.toLoc(params.getTextDocument());
        closeFile(loc);
        if (safeLanguage(loc).isPresent()) {
            facts(loc).close(loc);
        }
        // If the closed file no longer exists (e.g., if an untitled file is closed without ever having been saved),
        // we mimic a delete event to ensure all diagnostics are cleared.
        if (!URIResolverRegistry.getInstance().exists(loc)) {
            didDeleteFiles(new DeleteFilesParams(List.of(new FileDelete(params.getTextDocument().getUri()))));
        }
    }

    @Override
    public void didDeleteFiles(DeleteFilesParams params) {
        // This method might also be called when files are deleted that aren't
        // tracked by this text document service. "Special care" is needed to
        // silently ignore such files (without throwing exceptions).
        for (var f : params.getFiles()) {
            var loc = Locations.toLoc(f.getUri());
            // Special care: Cannot use method `language`, because it throws when `safeLanguage` returns an empty optional.
            var language = safeLanguage(loc);
            if (language.isPresent()) {
                // Special care: Cannot use method `facts`, because it throws when `get` returns `null`.
                var facts = this.facts.get(language.get());
                if (facts != null) {
                    facts.remove(loc);
                }
            }
        }
    }

    private void triggerAnalyzer(TextDocumentState state, Duration delay) {
        var location = state.getLocation();
        if (safeLanguage(state.getLocation()).isPresent()) {
            logger.trace("Triggering analyzer for {}", location);
            var fileFacts = facts(location);
            fileFacts.invalidateAnalyzer(location);
            fileFacts.calculateAnalyzer(location, state.getCurrentTreeAsync(true), state.getCurrentContent(), delay);
        } else {
            logger.debug("Not triggering analyzer, since no language is registered for {}", location);
        }
    }

    private void triggerBuilder(TextDocumentIdentifier doc) {
        var location = Locations.toLoc(doc);
        if (safeLanguage(location).isPresent()) {
            logger.trace("Triggering builder for {}", doc.getUri());
            var fileFacts = facts(location);
            fileFacts.invalidateBuilder(location);
            fileFacts.calculateBuilder(location, getFile(location).getCurrentTreeAsync(true));
        } else {
            logger.debug("Not triggering builder, since no language is registered for {}", location);
        }
    }

    @Override
    public CompletableFuture<List<? extends CodeLens>> codeLens(CodeLensParams params) {
        logger.trace("codeLens for: {}", params.getTextDocument().getUri());
        ISourceLocation loc = Locations.toLoc(params.getTextDocument());
        TextDocumentState file = getFile(loc);
        ILanguageContributions contrib = contributions(loc);

        return recoverExceptions(file.getCurrentTreeAsync(true)
            .thenApply(Versioned::get)
            .thenApply(contrib::codeLens)
            .thenCompose(InterruptibleFuture::get)
            .thenApply(s -> s.stream()
                .map(e -> locCommandTupleToCodeLense(contrib.getName(), e))
                .collect(Collectors.toList())
            ), () -> null);
    }


    @Override
    public CompletableFuture<Either3<Range, PrepareRenameResult, PrepareRenameDefaultBehavior>> prepareRename(
            PrepareRenameParams params) {
        logger.trace("prepareRename for: {}", params.getTextDocument().getUri());
        ISourceLocation location = Locations.toLoc(params.getTextDocument());
        ILanguageContributions contribs = contributions(location);
        Position pos = params.getPosition();
        return getFile(location)
            .getCurrentTreeAsync(true) // It is the responsibility of the language contribution to handle the case where the tree contains parse errors
            .thenApply(Versioned::get)
            .thenCompose(tree -> computeRenameRange(contribs, pos.getLine(), pos.getCharacter(), tree))
            .thenApply(loc -> {
                if (loc.equals(URIUtil.unknownLocation())) {
                    throw new ResponseErrorException(new ResponseError(ResponseErrorCode.RequestFailed, "Rename not possible", pos));
                }
                return Either3.forFirst(Locations.toRange(loc, getColumnMaps()));
            });
    }

    private CompletableFuture<ISourceLocation> computeRenameRange(final ILanguageContributions contribs, final int startLine,
            final int startColumn, ITree tree) {
        IList focus = TreeSearch.computeFocusList(tree, startLine+1, startColumn);
        if (focus.isEmpty()) {
            throw new ResponseErrorException(new ResponseError(ResponseErrorCode.RequestFailed, "No focus found at " + startLine + ":" + startColumn,
                    TreeAdapter.getLocation(tree)));
        }
        return contribs.prepareRename(focus).get();
    }

    @Override
    public CompletableFuture<WorkspaceEdit> rename(RenameParams params) {
        logger.trace("rename for: {}, new name: {}", params.getTextDocument().getUri(), params.getNewName());
        ISourceLocation loc = Locations.setPosition(Locations.toLoc(params.getTextDocument()), params.getPosition(), getColumnMaps());
        ILanguageContributions contribs = contributions(loc);
        return getFile(loc)
                .getCurrentTreeAsync(true)
                .thenApply(Versioned::get)
                .thenCompose(tree -> computeRename(contribs,
                        loc.getBeginLine(), loc.getBeginColumn(), params.getNewName(), tree));
    }

    private CompletableFuture<WorkspaceEdit> computeRename(final ILanguageContributions contribs, final int startLine,
            final int startColumn, String newName, ITree tree) {
        IList focus = TreeSearch.computeFocusList(tree, startLine, startColumn);
        if (focus.isEmpty()) {
            throw new ResponseErrorException(new ResponseError(ResponseErrorCode.RequestFailed, "No focus found at " + startLine + ":" + startColumn,
                    TreeAdapter.getLocation(tree)));
        }
        return contribs.rename(focus, newName)
                .thenApply(tuple -> {
                    IList documentEdits = (IList) tuple.get(0);
                    showMessages(availableClient(), (ISet) tuple.get(1));
                    return DocumentChanges.translateDocumentChanges(documentEdits, getColumnMaps());
                })
                .get();
    }

    private static void showMessages(LanguageClient client, ISet messages) {
        // If any message is an error, throw a ResponseErrorException
        for (var msg : messages) {
            var message = (IConstructor) msg;
            if (message.getName().equals("error")) {
                throw new ResponseErrorException(
                    new ResponseError(ResponseErrorCode.RequestFailed, "Rename failed: " + ((IString) message.get("msg")).getValue(), null));
            }
        }

        for (var msg : messages) {
            client.showMessage(Message.toMessageParams((IConstructor) msg));
        }
    }

    @Override
    public void didCreateFiles(CreateFilesParams params) {
        // This is fine, as long as `ParametricWorkspaceService` doet not claim to support the `didCreateFiles` capability.
        throw new UnsupportedOperationException("Unimplemented method 'didCreateFiles'");
    }

    @Override
    public void didRenameFiles(RenameFilesParams params, List<WorkspaceFolder> workspaceFolders) {
        Map<ILanguageContributions, List<FileRename>> byContrib =  bundleRenamesByContribution(params.getFiles());
        for (var entry : byContrib.entrySet()) {
            ILanguageContributions contrib = entry.getKey();
            List<FileRename> renames = entry.getValue();

            IList renameDocumentEdits = renames.stream().map(rename -> fileRenameToDocumentEdit(rename)).collect(VF.listWriter());

            contrib.didRenameFiles(renameDocumentEdits)
                .thenAccept(res -> {
                    var edits = (IList) res.get(0);
                    var messages = (ISet) res.get(1);
                    var client = availableClient();
                    showMessages(client, messages);

                    if (edits.isEmpty()) {
                        return;
                    }

                    WorkspaceEdit changes = DocumentChanges.translateDocumentChanges(edits, getColumnMaps());
                    client.applyEdit(new ApplyWorkspaceEditParams(changes, "Rename files")).thenAccept(editResponse -> {
                        if (!editResponse.isApplied()) {
                            throw new RuntimeException("didRenameFiles resulted in a list of edits but applying them failed"
                                + (editResponse.getFailureReason() != null ? (": " + editResponse.getFailureReason()) : ""));
                        }
                    });
                })
                .get()
                .exceptionally(e -> {
                    var cause = e.getCause();
                    logger.catching(Level.ERROR, cause);
                    var message = "unknown error";
                    if (cause != null && cause.getMessage() != null) {
                        message = cause.getMessage();
                    }
                    availableClient().showMessage(new MessageParams(MessageType.Error, message));
                    return null; // Return of type `Void` is unused, but required
                });
        }
    }

    private Map<ILanguageContributions, List<FileRename>> bundleRenamesByContribution(List<FileRename> allRenames) {
        Map<ILanguageContributions, List<FileRename>> bundled = new HashMap<>();
        for (FileRename rename : allRenames) {
            var l = Locations.toLoc(rename.getNewUri());
            var language = safeLanguage(l);
            if (language.isPresent()) {
                ILanguageContributions contrib = contributions.get(language.get());
                if (contrib != null) {
                    bundled.computeIfAbsent(contrib, k -> new ArrayList<>()).add(rename);
                }
            }
        }

        return bundled;
    }

    private IConstructor fileRenameToDocumentEdit(FileRename rename) {
        ISourceLocation from = Locations.toLoc(rename.getOldUri());
        ISourceLocation to = Locations.toLoc(rename.getNewUri());
        return VF.constructor(renamedConstructor, from, to);
    }

    @Override
    public CompletableFuture<List<InlayHint>> inlayHint(InlayHintParams params) {
        logger.trace("inlayHint for: {}", params.getTextDocument().getUri());
        ISourceLocation loc = Locations.toLoc(params.getTextDocument());
        TextDocumentState file = getFile(loc);
        ILanguageContributions contrib = contributions(loc);
        return recoverExceptions(file.getLastTreeAsync(false)
                .thenApply(Versioned::get)
                .thenApply(contrib::inlayHint)
                .thenCompose(InterruptibleFuture::get)
                .thenApply(s -> s.stream()
                    .map(this::rowToInlayHint)
                    .collect(Collectors.toList())
            ), () -> null);
    }


    private static <T> CompletableFuture<T> recoverExceptions(CompletableFuture<T> future, Supplier<T> defaultValue) {
        return future
            .exceptionally(e -> {
                logger.error("Operation failed with", e);
                return defaultValue.get();
            });
    }

    private InlayHint rowToInlayHint(IValue v) {
        // unpack rascal value
        var t = (IConstructor) v;
        var loc =(ISourceLocation) t.get("position");
        var label = ((IString) t.get("label")).getValue();
        var kind = (IConstructor) t.get("kind");
        var tKW = t.asWithKeywordParameters();
        var toolTip = KeywordParameter.get("toolTip", tKW, (String) null);
        var atEnd = KeywordParameter.get("atEnd", tKW, false);

        // translate to lsp
        var result = new InlayHint(Locations.toPosition(loc, getColumnMaps(), atEnd), Either.forLeft(label.trim()));
        result.setKind(kind.getName().equals("type") ? InlayHintKind.Type : InlayHintKind.Parameter);
        result.setPaddingLeft(label.startsWith(" "));
        result.setPaddingRight(label.endsWith(" "));
        if (toolTip != null && toolTip.length() > 0) {
            result.setTooltip(toolTip);
        }
        return result;
    }

    private CodeLens locCommandTupleToCodeLense(String languageName, IValue v) {
        ITuple t = (ITuple) v;
        ISourceLocation loc = (ISourceLocation) t.get(0);
        IConstructor command = (IConstructor) t.get(1);

        return new CodeLens(Locations.toRange(loc, getColumnMaps()), CodeActions.constructorToCommand(dedicatedLanguageName, languageName, command), null);
    }

    @Override
    public CompletableFuture<List<ColorInformation>> documentColor(DocumentColorParams params) {
        logger.trace("documentColor for: {}", params.getTextDocument().getUri());
        ISourceLocation loc = Locations.toLoc(params.getTextDocument());
        TextDocumentState file = getFile(loc);
        ILanguageContributions contrib = contributions(loc);
        return recoverExceptions(file.getLastTreeAsync(false)
                .thenApply(Versioned::get)
                .thenApply(contrib::documentColor)
                .thenCompose(InterruptibleFuture::get)
                .thenApply(s -> s.stream()
                    .map(this::colorTupleToColorInformation)
                    .collect(Collectors.toList())
            ), Collections::emptyList);
    }

    @Override
    public CompletableFuture<List<ColorPresentation>> colorPresentation(ColorPresentationParams params) {
        logger.trace("colorPresentation for: {}", params.getTextDocument().getUri());
        ISourceLocation loc = Locations.toLoc(params.getTextDocument());
        ILanguageContributions contrib = contributions(loc);
        ISourceLocation range = Locations.setRange(loc, params.getRange(), getColumnMaps());
        IConstructor color = DocumentColor.toRascal(params.getColor());
        return recoverExceptions(contrib.colorPresentation(range, color).get()
                .thenApply(s -> s.stream()
                    .map(this::colorTupleToColorPresentation)
                    .collect(Collectors.toList())
            ), Collections::emptyList);
    }

    private ColorInformation colorTupleToColorInformation(IValue v) {
        // Unpack rascal value: tuple (loc range, Color color)
        ITuple t = (ITuple) v;
        Range range = Locations.toRange((ISourceLocation) t.get(0), getColumnMaps());
        Color color = DocumentColor.toLSP((IConstructor) t.get(1));
        return new ColorInformation(range, color);
    }

    private ColorPresentation colorTupleToColorPresentation(IValue v) {
        // Unpack rascal value: tuple (str label, list[TextEdit] edits)
        ITuple t = (ITuple) v;
        var label = ((IString) t.get(0)).getValue();
        var edits = DocumentChanges.translateTextEdits((IList) t.get(1), getColumnMaps());
        var result = new ColorPresentation(label);
        if (!edits.isEmpty()) {
            result.setTextEdit(edits.get(0));
            result.setAdditionalTextEdits(edits.subList(1, edits.size()));
        }
        return result;
    }

    private Optional<String> safeLanguage(ISourceLocation loc) {
        return languageByExtension(loc, registeredExtensions);
    }

    public static Optional<String> languageByExtension(ISourceLocation loc, Map<String, String> languagesByExtension) {
        var ext = extension(loc);
        var languages = languagesByExtension.values().stream().collect(Collectors.toSet());
        if ("".equals(ext)) {
            if (languages.size() == 1) {
                logger.trace("File was opened without an extension; falling back to the single registered language for: {}", loc);
                return languages.stream().findFirst();
            } else {
                logger.error("File was opened without an extension and there are multiple languages registered, so we cannot pick a fallback for: {}", loc);
                return Optional.empty();
            }
        }
        return Optional.ofNullable(languagesByExtension.get(ext));
    }

    private String language(ISourceLocation loc) {
        return safeLanguage(loc).orElseThrow(() ->
            new UnsupportedOperationException(String.format("Rascal Parametric LSP has no support for this file, since no language is registered for extension '%s': %s", extension(loc), loc))
        );
    }

    private ILanguageContributions contributions(ISourceLocation doc) {
        return safeLanguage(doc)
            .map(contributions::get)
            .map(ILanguageContributions.class::cast)
            .flatMap(Optional::ofNullable)
            .orElseGet(() -> new NoContributions(extension(doc), exec));
    }

    private static String extension(ISourceLocation doc) {
        return URIUtil.getExtension(doc);
    }

    @Override
    @SuppressWarnings("java:S1905") // cast necessary for CF
    public Collection<String> extensions() {
        return (Collection<String>) registeredExtensions.keySet();
    }

    private ParametricFileFacts facts(ISourceLocation doc) {
        var lang = language(doc);
        ParametricFileFacts fact = facts.get(lang);

        if (fact == null) {
            throw new ResponseErrorException(new ResponseError(ResponseErrorCode.RequestFailed, String.format("Unknown language %s of file %s", lang, doc), null));
        }

        return fact;
    }

    private TextDocumentState open(TextDocumentItem doc, long timestamp) {
        return openFile(doc, l -> contributions(l)::parsing, timestamp, exec);
    }

    private CompletableFuture<SemanticTokens> getSemanticTokens(TextDocumentIdentifier doc) {
        var loc = Locations.toLoc(doc);
        var specialCaseHighlighting = contributions(loc).specialCaseHighlighting();
        return recoverExceptions(getFile(loc).getCurrentTreeAsync(true)
                .thenApply(Versioned::get)
                .thenCombineAsync(specialCaseHighlighting, tokenizer::semanticTokensFull, exec)
                .whenComplete((r, e) ->
                    logger.trace("Semantic tokens success, reporting {} tokens back", r == null ? 0 : r.getData().size() / 5)
                )
            , () -> new SemanticTokens(Collections.emptyList()));
    }

    @Override
    public CompletableFuture<SemanticTokens> semanticTokensFull(SemanticTokensParams params) {
        logger.debug("semanticTokensFull: {}", params.getTextDocument());
        return getSemanticTokens(params.getTextDocument());
    }

    @Override
    public CompletableFuture<Either<SemanticTokens, SemanticTokensDelta>> semanticTokensFullDelta(
            SemanticTokensDeltaParams params) {
        logger.debug("semanticTokensFullDelta: {}", params.getTextDocument());
        return getSemanticTokens(params.getTextDocument()).thenApply(Either::forLeft);
    }

    @Override
    public CompletableFuture<SemanticTokens> semanticTokensRange(SemanticTokensRangeParams params) {
        logger.debug("semanticTokensRange: {}", params.getTextDocument());
        return getSemanticTokens(params.getTextDocument());
    }

    @Override
    public CompletableFuture<List<Either<SymbolInformation, DocumentSymbol>>> documentSymbol(DocumentSymbolParams params) {
        logger.debug("Outline/documentSymbol: {}", params.getTextDocument());

        ISourceLocation location = Locations.toLoc(params.getTextDocument());
        TextDocumentState file = getFile(location);
        ILanguageContributions contrib = contributions(location);
        return recoverExceptions(file.getCurrentTreeAsync(true)
            .thenApply(Versioned::get)
            .thenApply(contrib::documentSymbol)
            .thenCompose(InterruptibleFuture::get)
            .thenApply(documentSymbols -> DocumentSymbols.toLSP(documentSymbols, getColumnMap(file.getLocation())))
            , Collections::emptyList);
    }

    @Override
    public CompletableFuture<List<Either<Command, CodeAction>>> codeAction(CodeActionParams params) {
        logger.debug("codeAction: {}", params);

        var location = Locations.setPosition(Locations.toLoc(params.getTextDocument()), params.getRange().getStart(), getColumnMaps());
        final ILanguageContributions contribs = contributions(location);

        // first we make a future stream for filtering out the "fixes" that were optionally sent along with earlier diagnostics
        // and which came back with the codeAction's list of relevant (in scope) diagnostics:
        // CompletableFuture<Stream<IValue>>
        var quickfixes = CodeActions.extractActionsFromDiagnostics(params, contribs::parseCodeActions, exec);

        // here we dynamically ask the contributions for more actions,
        // based on the cursor position in the file and the current parse tree
        CompletableFuture<Stream<IValue>> codeActions = recoverExceptions(
            getFile(location)
                .getCurrentTreeAsync(true)
                .thenApply(Versioned::get)
                .thenCompose(tree -> computeCodeActions(contribs, location.getBeginLine(), location.getBeginColumn(), tree))
                .thenApply(IList::stream)
            , Stream::empty)
            ;

        // final merging the two streams of commmands, and their conversion to LSP Command data-type
        return CodeActions.mergeAndConvertCodeActions(this, dedicatedLanguageName, contribs.getName(), quickfixes, codeActions);
    }

    @Override
    public CompletableFuture<List<? extends TextEdit>> formatting(DocumentFormattingParams params) {
        logger.debug("Formatting: {}", params);

        var file = Locations.toLoc(params.getTextDocument());
        var contribs = contributions(file);

        return getFile(file)
            .getCurrentTreeAsync(true)
            .thenApply(Versioned::get)
            .thenCompose(tree -> contribs.formatting(VF.list(tree), FormattingOptionsTool.translate(params.getOptions())).get())
            .thenApply(l -> DocumentChanges.translateTextEdits(l, getColumnMaps()));
    }

    private InterruptibleFuture<IList> formatRange(ITree tree, Range range, IConstructor opts, ILanguageContributions contribs) {
        var focus = TreeSearch.computeFocusList(tree, Locations.setRange(TreeAdapter.getLocation(tree).top(), range, getColumnMaps()));
        return contribs.formatting(focus, opts);
    }

    @Override
    public CompletableFuture<List<? extends TextEdit>> rangeFormatting(DocumentRangeFormattingParams params) {
        logger.debug("Formatting range: {}", params);

        var file = Locations.toLoc(params.getTextDocument());
        var contribs = contributions(file);

        return getFile(file)
            .getCurrentTreeAsync(true)
            .thenApply(Versioned::get)
            .thenCompose(tree -> formatRange(tree, params.getRange(), FormattingOptionsTool.translate(params.getOptions()), contribs).get())
            .thenApply(l -> DocumentChanges.translateTextEdits(l, getColumnMaps()));
    }

    @Override
    public CompletableFuture<List<? extends TextEdit>> rangesFormatting(DocumentRangesFormattingParams params) {
        logger.debug("Formatting ranges: {}", params);

        var file = Locations.toLoc(params.getTextDocument());
        var contribs = contributions(file);

        return getFile(file)
            .getCurrentTreeAsync(true)
            .thenApply(Versioned::get)
            .thenCompose(tree -> {
                var opts = FormattingOptionsTool.translate(params.getOptions());
                var rangeResults = params.getRanges().stream()
                    .map(r -> formatRange(tree, r, opts, contribs).get());
                return CompletableFutureUtils.reduce(rangeResults, exec);
            })
            .thenApply(ranges -> {
                var l = VF.listWriter();
                ranges.forEach(l::appendAll);
                return l.done();
            })
            .thenApply(l -> DocumentChanges.translateTextEdits(l, getColumnMaps()));
    }

    private CompletableFuture<IList> computeCodeActions(final ILanguageContributions contribs, final int startLine, final int startColumn, ITree tree) {
        IList focus = TreeSearch.computeFocusList(tree, startLine, startColumn);

        if (!focus.isEmpty()) {
            return contribs.codeAction(focus).get();
        }
        else {
            logger.log(Level.DEBUG, "no tree focus found at {}:{}", startLine, startColumn);
            return CompletableFutureUtils.completedFuture(VF.list(), exec);
        }
    }

    private <T> CompletableFuture<List<T>> lookup(SummaryLookup<T> lookup, TextDocumentIdentifier doc, Position cursor) {
        var loc = Locations.toLoc(doc);
        return getFile(loc)
            .getCurrentTreeAsync(true)
            .thenApply(tree -> facts(loc).lookupInSummaries(lookup, loc, tree, cursor))
            .thenCompose(Function.identity());
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> definition(DefinitionParams params) {
        logger.debug("Definition: {} at {}", params.getTextDocument(), params.getPosition());
        return recoverExceptions(
            lookup(ParametricSummary::definitions, params.getTextDocument(), params.getPosition())
            .thenApply(d -> {
                logger.debug("Definitions: {}", d);
                return d;
            })
            .thenApply(Either::forLeft)
            , () -> Either.forLeft(Collections.emptyList()));
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> declaration(DeclarationParams params) {
        logger.debug("Declaration: {} at {}", params.getTextDocument(), params.getPosition());
        return recoverExceptions(
            lookup(ParametricSummary::declarations, params.getTextDocument(), params.getPosition())
            .thenApply(d -> {
                logger.debug("Declarations: {}", d);
                return d;
            })
            .thenApply(Either::forLeft)
            , () -> Either.forLeft(Collections.emptyList()));
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> typeDefinition(TypeDefinitionParams params) {
        logger.debug("TypeDefinition: {} at {}", params.getTextDocument(), params.getPosition());
        return recoverExceptions(
            lookup(ParametricSummary::typeDefinitions, params.getTextDocument(), params.getPosition())
            .thenApply(Either::forLeft)
            , () -> Either.forLeft(Collections.emptyList()));
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> implementation(ImplementationParams params) {
        logger.debug("Implementation: {} at {}", params.getTextDocument(), params.getPosition());
        return recoverExceptions(
            lookup(ParametricSummary::implementations, params.getTextDocument(), params.getPosition())
            .thenApply(Either::forLeft)
            , () -> Either.forLeft(Collections.emptyList()));
    }

    @Override
    public CompletableFuture<List<? extends Location>> references(ReferenceParams params) {
        logger.debug("References: {} at {}", params.getTextDocument(), params.getPosition());
        return recoverExceptions(
            lookup(ParametricSummary::references, params.getTextDocument(), params.getPosition())
            .thenApply(l -> l) // hack to help compiler see type
            , Collections::emptyList);
    }

    @Override
    public CompletableFuture<@Nullable Hover> hover(HoverParams params) {
        logger.debug("Hover: {} at {}", params.getTextDocument(), params.getPosition());
        return recoverExceptions(
            lookup(ParametricSummary::hovers, params.getTextDocument(), params.getPosition())
            .thenApply(Hover::new)
            , () -> null);
    }

    @Override
    public CompletableFuture<List<FoldingRange>> foldingRange(FoldingRangeRequestParams params) {
        logger.debug("Folding range: {}", params.getTextDocument());
        TextDocumentState file = getFile(Locations.toLoc(params.getTextDocument()));
        return recoverExceptions(file.getCurrentTreeAsync(true).thenApply(Versioned::get).thenApply(FoldingRanges::getFoldingRanges)
            .whenComplete((r, e) ->
                logger.trace("Folding regions success, reporting {} regions back", r == null ? 0 : r.size())
            ), Collections::emptyList);
    }

    @Override
    public CompletableFuture<List<SelectionRange>> selectionRange(SelectionRangeParams params) {
        logger.debug("Selection range: {} at {}", params.getTextDocument(), params.getPositions());
        ISourceLocation loc = Locations.toLoc(params.getTextDocument());
        ILanguageContributions contrib = contributions(loc);
        TextDocumentState file = getFile(loc);

        CompletableFuture<Function<IList, CompletableFuture<IList>>> computeSelection = contrib.providesSelectionRange().thenApply(hasDef -> {
            if (!hasDef.booleanValue()) {
                logger.debug("Selection range not implemented; falling back to default implementation ({})", params.getTextDocument());
                return focus -> CompletableFutureUtils.completedFuture(SelectionRanges.uniqueTreeLocations(focus), exec);
            }
            return focus -> contrib.selectionRange(focus).get();
        });

        return recoverExceptions(file.getCurrentTreeAsync(true)
                .thenApply(Versioned::get)
                .thenCompose(t -> CompletableFutureUtils.reduce(params.getPositions().stream()
                    .map(p -> Locations.setPosition(loc, p, getColumnMaps()))
                    .map(p -> computeSelection
                        .thenCompose(compute -> compute.apply(TreeSearch.computeFocusList(t, p.getBeginLine(), p.getBeginColumn())))
                        .thenApply(selection -> SelectionRanges.toSelectionRange(p, selection, getColumnMaps())))
                    .collect(Collectors.toUnmodifiableList()), exec)),
            Collections::emptyList);
    }

    @Override
    public CompletableFuture<List<CallHierarchyItem>> prepareCallHierarchy(CallHierarchyPrepareParams params) {
        final var loc = Locations.setPosition(Locations.toLoc(params.getTextDocument()), params.getPosition(), getColumnMaps());
        final var contrib = contributions(loc);
        final var file = getFile(loc);

        return recoverExceptions(file.getCurrentTreeAsync(true)
            .thenApply(Versioned::get)
            .thenCompose(t ->
                contrib.prepareCallHierarchy(TreeSearch.computeFocusList(t, loc.getBeginLine(), loc.getBeginColumn()))
                    .get()
                    .thenApply(items -> {
                        var ch = new CallHierarchy(exec);
                        return items.stream()
                            .map(IConstructor.class::cast)
                            .map(ci -> ch.toLSP(ci, getColumnMaps()))
                            .collect(Collectors.toList());
                    })), Collections::emptyList);
    }

    private <T> CompletableFuture<List<T>> incomingOutgoingCalls(BiFunction<CallHierarchyItem, List<Range>, T> constructor, CallHierarchyItem source, CallHierarchy.Direction direction) {
        final var contrib = contributions(Locations.toLoc(source.getUri()));
        var ch = new CallHierarchy(exec);
        return ch.toRascal(source, contrib::parseCallHierarchyData, getColumnMaps())
            .thenCompose(sourceItem -> contrib.incomingOutgoingCalls(sourceItem, ch.direction(direction)).get())
            .thenApply(callRel -> {
                // we need to maintain the order
                var orderedEdges = new LinkedHashMap<IConstructor, List<Range>>();
                for (var entry : callRel) {
                    var ciItem = (IConstructor)((ITuple)entry).get(0);
                    var sites = orderedEdges.computeIfAbsent(ciItem, _k -> new ArrayList<>());
                    var callSite = (ISourceLocation)((ITuple)entry).get(1);
                    sites.add(Locations.toRange(callSite, getColumnMaps()));
                }
                return orderedEdges.entrySet().stream()
                    .map(entry -> constructor.apply(ch.toLSP(entry.getKey(), getColumnMaps()), entry.getValue()))
                    .collect(Collectors.toList());
            });
    }

    @Override
    public CompletableFuture<List<CallHierarchyIncomingCall>> callHierarchyIncomingCalls(CallHierarchyIncomingCallsParams params) {
        return recoverExceptions(incomingOutgoingCalls(CallHierarchyIncomingCall::new, params.getItem(), CallHierarchy.Direction.INCOMING), Collections::emptyList);
    }

    @Override
    public CompletableFuture<List<CallHierarchyOutgoingCall>> callHierarchyOutgoingCalls(CallHierarchyOutgoingCallsParams params) {
        return recoverExceptions(incomingOutgoingCalls(CallHierarchyOutgoingCall::new, params.getItem(), CallHierarchy.Direction.OUTGOING), Collections::emptyList);
    }

    @Override
    public CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(CompletionParams params) {
        logger.debug("Completion: {} at {} with {}", params.getTextDocument(), params.getPosition(), params.getContext());

        var loc = Locations.setPosition(Locations.toLoc(params.getTextDocument()), params.getPosition(), getColumnMaps());
        var contrib = contributions(loc);
        var file = getFile(loc);

        return recoverExceptions(file.getCurrentTreeAsync(true)
            .thenApply(Versioned::get)
            .thenCompose(t -> {
                var completion = new Completion();
                var focus = TreeSearch.computeFocusList(t, loc.getBeginLine(), loc.getBeginColumn());
                var cursorOffset = loc.getBeginColumn() - TreeAdapter.getLocation((ITree) focus.get(0)).getBeginColumn();
                return contrib.completion(focus, VF.integer(cursorOffset), completion.triggerKindToRascal(params.getContext())).get()
                    .thenApply(ci -> completion.toLSP(this, ci, dedicatedLanguageName, contrib.getName(), loc.getBeginLine(), getColumnMaps().get(loc)));
            })
            .thenApply(Either::forLeft), () -> Either.forLeft(Collections.emptyList()));
    }

    @Override
    public synchronized void registerLanguage(LanguageParameter lang) {
        logger.info("registerLanguage({})", lang.getName());

        var clientCopy = (IBaseLanguageClient) availableClient();
        var multiplexer = contributions.computeIfAbsent(lang.getName(),
            t -> new LanguageContributionsMultiplexer(lang.getName(), exec)
        );
        var fact = facts.computeIfAbsent(lang.getName(), t ->
            new ParametricFileFacts(clientCopy, exec, getColumnMaps(), multiplexer)
        );

        var parserConfig = lang.getPrecompiledParser();
        if (parserConfig != null) {
            try {
                var location = parserConfig.getParserLocation();
                if (URIResolverRegistry.getInstance().exists(location)) {
                    logger.debug("Got precompiled definition: {}", parserConfig);
                    multiplexer.addContributor(buildContributionKey(lang) + "$parser", new ParserOnlyContribution(lang.getName(), parserConfig, exec));
                }
                else {
                    logger.error("Defined precompiled parser ({}) does not exist", parserConfig);
                }
            }
            catch (FactParseError e) {
                logger.error("Error parsing location in precompiled parser specification (we expect a rascal loc)", e);
            }
        }

        multiplexer.addContributor(buildContributionKey(lang),
            new InterpretedLanguageContributions(lang, this, availableWorkspaceService(), clientCopy, exec));

        fact.reloadContributions();

        for (var extension: lang.getExtensions()) {
            this.registeredExtensions.put(extension, lang.getName());
        }

        // If we opened any files with this extension before, now associate them with contributions
        var extensions = Arrays.asList(lang.getExtensions());
        for (var f : getOpenFiles()) {
            if (extensions.contains(extension(f))) {
                logger.trace("File of language {} - updating state: {}", lang.getName(), f);
                refreshFileState(f);
            }
        }

        // Do this last, after the parser for open editors has been updated,
        // since this might trigger new requests on the editor contents.
        // `updateCapabilities`/`CapabilityRegistration::update` should never be called asynchronously, since that might re-order incoming updates.
        // Since `registerLanguage` is called from a single-threaded pool, calling it here is safe.
        // Note: `updateCapabilities` returns a void future, which we do not have to wait on.
        updateCapabilities();
    }

    private CompletableFuture<Void> refreshEditors() {
        var client = availableClient();
        // Do all in parallel, and return a future that completes when each of these completes
        return CompletableFutureUtils.reduce(List.of(
            client.refreshCodeLenses(),
            client.refreshDiagnostics(),
            client.refreshFoldingRanges(),
            client.refreshInlayHints(),
            client.refreshInlineValues(),
            client.refreshSemanticTokens()
        ), (v1, v2) -> null);
    }

    /**
     * Update the dynamic capabilities and refresh open editors.
     *
     * 1. Updates the capabilties given the current state of the language parameters.
     * 2. Refreshes open editors. Even when the capabilities did not change, the underlying language implementations might have. Therefore, a refresh is always required.
     */
    private synchronized CompletableFuture<Void> updateCapabilities() {
        return availableCapabilities()
            .update(buildLanguageParams())
            .thenCompose(v -> refreshEditors());
    }

    /**
     * Works iff `contributions` and `registeredExtensions` are in sync.
     * As long as this in only called from synchronized {@link registerLanguage}/{@link unregisterLanguage}, this should work fine.
     */
    private Collection<ICapabilityParams> buildLanguageParams() {
        var extensionsByLang = Maps.invert(registeredExtensions);
        return contributions.entrySet().stream().map(e -> new ICapabilityParams() {
            @Override
            public ILanguageContributions contributions() {
                return e.getValue();
            }

            @Override
            public Set<String> fileExtensions() {
                return extensionsByLang.getOrDefault(e.getKey(), Collections.emptySet());
            }

            @Override
            public Set<String> extensionLessSchemes() {
                return extensionLessSchemes;
            }
        }).collect(Collectors.toSet());
    }

    private void refreshFileState(ISourceLocation f) {
        f = f.top();
        // Since we cannot know what happened to this file before we were called, we need to be careful about races.
        // It might have been closed in the meantime, so we compute the new value if the key still exists, based on the current value.
        var state = changeParser(f, contributions(f)::parsing);
        if (state == null) {
            logger.debug("Updating the parser of {} failed, since it was closed.", f);
            return;
        }
        // Update open editor
        handleParsingErrors(state, state.getCurrentDiagnosticsAsync());
        triggerAnalyzer(state, NORMAL_DEBOUNCE);
    }

    private static String buildContributionKey(LanguageParameter lang) {
        return lang.getMainFunction() + "::" + lang.getMainFunction();
    }

    public static boolean doesUnregisterAllContributions(LanguageParameter lang) {
        return lang.getMainModule() == null || lang.getMainModule().isEmpty();
    }

    @Override
    public synchronized void unregisterLanguage(LanguageParameter lang) {
        logger.info("unregisterLanguage({})", lang.getName());
        boolean removeAll = doesUnregisterAllContributions(lang);
        if (!removeAll) {
            var contrib = contributions.get(lang.getName());
            if (contrib != null && !contrib.removeContributor(buildContributionKey(lang))) {
                logger.error("unregisterLanguage cleared everything, so removing all");
                // ok, so it was a clear after all
                removeAll = true;
            }
            else {
                var fact = facts.get(lang.getName());
                if (fact != null) {
                    fact.reloadContributions();
                }
            }
        }
        if (removeAll) {
            // clear the whole language
            logger.trace("unregisterLanguage({}) completely", lang.getName());

            for (var extension : lang.getExtensions()) {
                this.registeredExtensions.remove(extension);
            }
            facts.remove(lang.getName());
            contributions.remove(lang.getName());
        }

        // Should be called from the main, single-threaded request pool
        updateCapabilities().thenAccept(v -> {
            if (exitWhenEmpty && contributions.isEmpty()) {
                logger.debug("Shutting down; no more registered contributions for language " + dedicatedLanguageName);
                System.exit(0);
            }
        });
    }

    @Override
    public CompletableFuture<IValue> executeCommand(String languageName, String command) {
        ILanguageContributions contribs = contributions.get(languageName);

        if (contribs != null) {
            return contribs.execution(command).get();
        }
        else {
            logger.warn("ignoring command execution (no contributor configured for this language): {}, {} ", languageName, command);
            return CompletableFutureUtils.completedFuture(IRascalValueFactory.getInstance().string("No contributions configured for the language: " + languageName), exec);
        }
    }

    @Override
    public void cancelProgress(String progressId) {
        contributions.values().forEach(plex ->
            plex.cancelProgress(progressId));
    }

    @Override
    public InterruptibleFuture<Void> checkProject(CheckProjectRequest req) {
        throw new UnsupportedOperationException("ParametricTextDocumentService cannot check Rascal projects");
    }
}
