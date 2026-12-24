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
package org.rascalmpl.vscode.lsp.rascal.model;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.services.LanguageClient;
import org.rascalmpl.library.util.PathConfig;
import org.rascalmpl.library.util.PathConfig.RascalConfigMode;
import org.rascalmpl.uri.URIResolverRegistry;
import org.rascalmpl.uri.URIUtil;
import org.rascalmpl.util.locations.ColumnMaps;
import org.rascalmpl.values.parsetrees.ITree;
import org.rascalmpl.vscode.lsp.model.DiagnosticsReporter;
import org.rascalmpl.vscode.lsp.rascal.RascalLanguageServices;
import org.rascalmpl.vscode.lsp.rascal.conversion.Diagnostics;
import org.rascalmpl.vscode.lsp.util.Lists;
import org.rascalmpl.vscode.lsp.util.Versioned;
import org.rascalmpl.vscode.lsp.util.concurrent.CompletableFutureUtils;
import org.rascalmpl.vscode.lsp.util.concurrent.InterruptibleFuture;
import org.rascalmpl.vscode.lsp.util.concurrent.LazyUpdateableReference;
import org.rascalmpl.vscode.lsp.util.concurrent.ReplaceableFuture;
import org.rascalmpl.vscode.lsp.util.locations.Locations;

import io.usethesource.vallang.IConstructor;
import io.usethesource.vallang.ISet;
import io.usethesource.vallang.ISourceLocation;

public class FileFacts implements DiagnosticsReporter {
    private static final Logger logger = LogManager.getLogger(FileFacts.class);
    private final Executor exec;
    private final RascalLanguageServices rascal;
    private final LanguageClient client;
    private final Map<ISourceLocation, FileFact> files = new ConcurrentHashMap<>();
    private final ColumnMaps cm;
    private final PathConfigs confs;
    private final FileFact nopFact;

    @SuppressWarnings({"argument", "assignment"}) // passing `this` to `PathConfigDiagnostics` is fine, since no function on `this` will be called before we are fully initialized
    public FileFacts(Executor exec, RascalLanguageServices rascal, LanguageClient client, ColumnMaps cm) {
        this.exec = exec;
        this.rascal = rascal;
        this.client = client;
        this.cm = cm;
        this.confs = new PathConfigs(rascal, exec, new PathConfigDiagnostics(this, cm));
        this.nopFact = new FileFact() {
            @Override public void reportParseErrors(Versioned<List<Diagnostic>> msgs) { /* NOP */}
            @Override public void reportAnalyzeMessages(Versioned<List<Diagnostic>> msgs) { /* NOP */}
            @Override public void reportTypeCheckerMessages(List<Diagnostic> msgs) { /* NOP */ }
            @Override public void reportPathConfigMessages(List<Diagnostic> msgs) { /* NOP */ }
            @Override public void triggerAnalyzer(CompletableFuture<Versioned<ITree>> tree, Versioned<String> version, Duration delay) { /* NOP */ }
            @Override public void invalidate() { /* NOP */ }
            @Override public void close() { /* NOP */ }
            @Override public boolean hasDiagnostics() { return false; }
            @Override public void clearDiagnostics() { /* NOP */ }

            @Override
            public CompletableFuture<SummaryBridge> getSummary() {
                return CompletableFutureUtils.completedFuture(new SummaryBridge(), exec);
            }
        };
    }

    public void projectAdded(ISourceLocation _projectLocation) {
        // Since an open project might depend on the newly added project, we need to recompute all path configs
        confs.expungeAll();
    }

    public void projectRemoved(ISourceLocation projectLocation) {
        // Since an open project might depend on the removed project, we need to recompute all path configs
        confs.expungeAll();

        // Remove facts for all files in the project
        for (var f : files.keySet()) {
            if (URIUtil.isParentOf(projectLocation, f)) {
                remove(f);
            }
        }
    }

    public void invalidate(ISourceLocation file) {
        var f = get(file);
        if (f != null) {
            f.invalidate();
        }
    }

    public void triggerAnalyzer(ISourceLocation file, CompletableFuture<Versioned<ITree>> currentTreeAsync,
        Versioned<String> versioned, Duration delay) {
        getOrOpen(file).triggerAnalyzer(currentTreeAsync, versioned, delay);
    }

    public CompletableFuture<SummaryBridge> getSummary(ISourceLocation file) {
        return getOrOpen(file).getSummary();
    }

    @Override
    public void reportParseErrors(ISourceLocation file, Versioned<List<Diagnostic>> msgs) {
        getOrOpen(file).reportParseErrors(msgs);
    }

    public void reportTypeCheckerMessages(Map<ISourceLocation, ISet> messages) {
        Diagnostics.translateMessages(messages, Set.of("rsc", "xml"), cm).forEach((f, msgs) -> getOrOpen(f).reportTypeCheckerMessages(msgs));
    }

    public void reportPathConfigDiagnostics(PublishDiagnosticsParams diagnostics) {
        getOrOpen(Locations.toLoc(diagnostics.getUri())).reportPathConfigMessages(diagnostics.getDiagnostics());
    }

    private @Nullable FileFact get(ISourceLocation l) {
        var resolved = Locations.toClientLocation(l.top());
        return files.get(resolved);
    }

    private FileFact getOrOpen(ISourceLocation l) {
        var fact = get(l);
        if (fact != null) {
            return fact;
        }

        var resolved = Locations.toClientLocation(l.top());
        if (URIResolverRegistry.getInstance().exists(resolved)) {
            // The file exists, so there should be facts.
            // Someone might have raced past us, so we atomically check(again)-and-update and return the result.
            return files.computeIfAbsent(resolved, loc -> new ActualFileFact(loc, exec));
        }

        // Return dummy facts without modifying the map.
        return nopFact;
    }

    public PathConfig getPathConfig(ISourceLocation file, RascalConfigMode mode) {
        return confs.lookupConfig(file).get(mode);
    }

    public CompletableFuture<Boolean> hasCompatiblePathConfig(ISourceLocation file) {
        return confs.lookupConfig(file).isRascalLspCompatible();
    }

    /**
     * Delete a file, removing everything we know about it.
     */
    public void remove(ISourceLocation file) {
        // Remove it from the map
        var f = files.remove(Locations.toClientLocation(file.top()));
        if (f == null) {
            // Cannot remove what's not there
            return;
        }

        f.clearDiagnostics();
    }

    /** Close a file, preserving diagnostics if necessary. */
    public void close(ISourceLocation file) {
        var f = get(file);
        if (f == null) {
            // No need to close what's not open!
            return;
        }

        if (!f.hasDiagnostics() || !URIResolverRegistry.getInstance().exists(file)) {
            // If there are no messages for this file or the file has been deleted, we can remove everything.
            remove(file);
        } else {
            // If the file exists and has diagnostics, we need to keep the diagnostics alive, but we can do some light cleanup.
            f.close();
        }
    }

    private interface FileFact {
        void reportParseErrors(Versioned<List<Diagnostic>> msgs);
        void reportAnalyzeMessages(Versioned<List<Diagnostic>> msgs);
        void reportTypeCheckerMessages(List<Diagnostic> msgs);
        void reportPathConfigMessages(List<Diagnostic> msgs);
        CompletableFuture<SummaryBridge> getSummary();
        void triggerAnalyzer(CompletableFuture<Versioned<ITree>> tree, Versioned<String> version, Duration delay);
        void invalidate();
        void close();
        boolean hasDiagnostics();
        void clearDiagnostics();
    }

    private class ActualFileFact implements FileFact {
        private final ISourceLocation file;
        private final LazyUpdateableReference<InterruptibleFuture<SummaryBridge>> summary;
        private final AtomicReference<Versioned<List<Diagnostic>>> parseMessages = Versioned.atomic(-1, Collections.emptyList());
        private final AtomicReference<Versioned<String>> analyzerLatestVersion = new AtomicReference<>();
        private final AtomicReference<Versioned<List<Diagnostic>>> analyzerMessages = Versioned.atomic(-1, Collections.emptyList());
        private volatile List<Diagnostic> typeCheckerMessages = Collections.emptyList();
        private volatile List<Diagnostic> pathConfigMessages = Collections.emptyList();
        private final ReplaceableFuture<Map<ISourceLocation, List<Diagnostic>>> typeCheckResults;

        public ActualFileFact(ISourceLocation file, Executor exec) {
            this.file = file;
            this.typeCheckResults = ReplaceableFuture.completedFuture(Collections.emptyMap(), exec);
            this.summary = new LazyUpdateableReference<>(
                InterruptibleFuture.completedFuture(new SummaryBridge(), exec),
                r -> {
                    r.interrupt();
                    // only run get summary after the typechecker for this file is done running, because it needs the TPL
                    // (we cannot now global running type checkers, that is a different subject)
                    return InterruptibleFuture.flatten(typeCheckResults.get()
                        .<InterruptibleFuture<@Nullable IConstructor>>thenApply(o -> rascal.getSummary(file, f -> confs.lookupConfig(f).get(RascalConfigMode.COMPILER))), exec)
                        .thenApply(s -> s == null ? new SummaryBridge() : new SummaryBridge(file, s, cm));
                });
        }

        @Override
        public void reportParseErrors(Versioned<List<Diagnostic>> msgs) {
            if (Versioned.replaceIfNewer(parseMessages, msgs)) {
                sendDiagnostics();
            }
        }

        @Override
        public void reportAnalyzeMessages(Versioned<List<Diagnostic>> msgs) {
            if (Versioned.replaceIfNewer(analyzerMessages, msgs)) {
                sendDiagnostics();
            }
        }


        @Override
        public void reportTypeCheckerMessages(List<Diagnostic> msgs) {
            typeCheckerMessages = msgs;
            sendDiagnostics();
        }

        @Override
        public void reportPathConfigMessages(List<Diagnostic> msgs) {
            pathConfigMessages = msgs;
            sendDiagnostics();
        }

        private void sendDiagnostics() {
            if (client == null) {
                logger.debug("Cannot send diagnostics since the client hasn't been registered yet");
                return;
            }
            logger.trace("Sending diagnostics for: {}", file);
            client.publishDiagnostics(new PublishDiagnosticsParams(
                Locations.toUri(file).toString(),
                Lists.union(typeCheckerMessages, parseMessages.get().get(), analyzerMessages.get().get(), pathConfigMessages)));
        }

        @Override
        public CompletableFuture<SummaryBridge> getSummary() {
            return summary.get().get();
        }

        @Override
        public void invalidate() {
            summary.invalidate();
            typeCheckerMessages.clear();
            this.typeCheckResults.replace(
                rascal.checkFile(file, confs.lookupConfig(file).get(RascalConfigMode.COMPILER), exec)
                    .thenApply(m -> Diagnostics.translateMessages(m, Set.of("rsc"), cm))
            ).thenAccept(m -> m.forEach((f, msgs) -> getOrOpen(f).reportTypeCheckerMessages(msgs)));
        }

        @Override
        public void triggerAnalyzer(CompletableFuture<Versioned<ITree>> tree, Versioned<String> version,
            Duration delay) {
            version.debounce(analyzerLatestVersion, delay, ignored -> tree.thenCompose(this::analyzer), Collections.emptyList(), exec)
                .thenAccept(this::reportAnalyzeMessages);
        }

        private CompletableFuture<List<Diagnostic>> analyzer(Versioned<ITree> t) {
            return rascal.analyze(t.get())
                .thenApply(m -> Diagnostics.translateDiagnostics(m, cm))
                .get();
        }

        @Override
        public boolean hasDiagnostics() {
            return !parseMessages.get().get().isEmpty()
                || !analyzerMessages.get().get().isEmpty()
                || !typeCheckerMessages.isEmpty();
        }

        @Override
        public void close() {
            summary.invalidate();
        }

        @Override
        public void clearDiagnostics() {
            summary.invalidate();
            parseMessages.set(new Versioned<>(-1, Collections.emptyList()));
            analyzerMessages.set(new Versioned<>(-1, Collections.emptyList()));
            typeCheckerMessages.clear();
            typeCheckResults.replace(CompletableFutureUtils.completedFuture(Map.of(), exec));
            client.publishDiagnostics(new PublishDiagnosticsParams(Locations.toUri(file).toString(), List.of()));
        }
    }


}
