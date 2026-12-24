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

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import java.io.IOException;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.rascalmpl.library.Prelude;
import org.rascalmpl.library.util.PathConfig;
import org.rascalmpl.library.util.PathConfig.RascalConfigMode;
import org.rascalmpl.uri.ISourceLocationWatcher.ISourceLocationChanged;
import org.rascalmpl.uri.URIResolverRegistry;
import org.rascalmpl.uri.URIUtil;
import org.rascalmpl.values.IRascalValueFactory;
import org.rascalmpl.vscode.lsp.rascal.RascalLanguageServices;
import org.rascalmpl.vscode.lsp.util.concurrent.CompletableFutureUtils;
import org.rascalmpl.vscode.lsp.xml.PomAnalyzer;

import io.usethesource.vallang.IConstructor;
import io.usethesource.vallang.ISourceLocation;

/**
 * Keep track of changing path configs for every project root
 * It does assume the watch is correctly implemented.
 */
public class PathConfigs {
    private static final Logger logger = LogManager.getLogger(PathConfigs.class);
    private static final long UPDATE_DELAY = TimeUnit.SECONDS.toNanos(5);

    private static final URIResolverRegistry reg = URIResolverRegistry.getInstance();
    private final Map<ISourceLocation, CachedPathConfig> currentPathConfigs = new ConcurrentHashMap<>();
    private final PathConfigUpdater updater = new PathConfigUpdater(currentPathConfigs);
    private final LoadingCache<ISourceLocation, ISourceLocation> translatedRoots =
        Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(20))
            .build(PathConfigs::inferProjectRoot);

    private final RascalLanguageServices rascal;
    private final Executor executor;
    private final PathConfigDiagnostics diagnostics;
    private final FileFacts facts;

    class CachedPathConfig {
        private final PathConfig compilerConfig;
        private final PathConfig externalConfig;

        private final Instant timestamp;
        // Whether the combination of Rascal and Rascal LSP versions is compatible
        private final CompletableFuture<Boolean> isRascalLspCompatible;

        private CachedPathConfig() {
            this(new PathConfig(), new PathConfig(), Instant.now(), CompletableFutureUtils.completedFuture(false, executor));
        }

        private CachedPathConfig(PathConfig compilerConfig, PathConfig externalConfig, Instant timestamp, CompletableFuture<Boolean> isRascalLspCompatible) {
            this.compilerConfig = compilerConfig;
            this.externalConfig = externalConfig;
            this.timestamp = timestamp;
            this.isRascalLspCompatible = isRascalLspCompatible;
        }

        PathConfig get(RascalConfigMode mode) {
            if (mode == RascalConfigMode.COMPILER) {
                return compilerConfig;
            } else if (mode == RascalConfigMode.INTERPRETER_EXTERNAL) {
                return externalConfig;
            }
            throw new IllegalArgumentException("Invalid config mode");
        }

        private boolean shouldBeRecomputed() {
            if (timestamp.plusSeconds(1).isAfter(Instant.now())) {
                // Previous config is less than a second old
                return false;
            }
            // Previous config had errors
            return compilerConfig.getMessages().stream()
                .filter(IConstructor.class::isInstance)
                .map(IConstructor.class::cast)
                .anyMatch(e -> "error".equals(e.getName()));
        }

        CompletableFuture<Boolean> isRascalLspCompatible() {
            return isRascalLspCompatible;
        }

    }

    public PathConfigs(RascalLanguageServices rascal, Executor executor, PathConfigDiagnostics diagnostics, FileFacts facts) {
        this.rascal = rascal;
        this.diagnostics = diagnostics;
        this.executor = executor;
        this.facts = facts;
        updater.start();
    }

    public void expungePathConfig(ISourceLocation project) {
        var projectRoot = inferProjectRoot(project);
        try {
            updater.unregisterProject(project);
        } catch (IOException e) {
            logger.warn("Unregistration of meta files for project {} failed.", project, e);
        }
        currentPathConfigs.remove(projectRoot);
    }

    public CachedPathConfig lookupConfig(ISourceLocation forFile) {
        forFile = forFile.top();

        if (!rascal.isOpenInWorkspace(forFile)) {
            return new CachedPathConfig();
        }

        ISourceLocation projectRoot = translatedRoots.get(forFile);
        var entry = currentPathConfigs.compute(projectRoot, (project, current) -> current == null || current.shouldBeRecomputed() ? buildPathConfig(project) : current);
        if (entry == null) {
            // This can only happen when the `compute` function throws an exception
            throw new RuntimeException(String.format("Path config computation for %s failed", projectRoot));
        }
        return entry;
    }

    private static long safeLastModified(ISourceLocation uri) {
        try {
            return reg.lastModified(uri);
        } catch (IOException e) {
            logger.debug("Cannot get last modified time of {}", uri, e);
            return Long.MAX_VALUE;
        }
    }


    private CachedPathConfig buildPathConfig(ISourceLocation projectRoot) {
        try {
            logger.debug("Building path config for: {}", projectRoot);
            var scheme = projectRoot.getScheme();
            if (scheme.startsWith("jar+") || scheme.equals("mvn")) {
                logger.error("We're asked to build a path config for {} which is not something that is possible", projectRoot);
                return new CachedPathConfig();
            }
            ISourceLocation manifest = URIUtil.getChildLocation(projectRoot, "META-INF/RASCAL.MF");
            if (reg.exists(manifest)) {
                updater.watchFile(projectRoot, manifest);
            }
            registerMavenWatches(reg, projectRoot);

            var result = updater.actualBuild(projectRoot);
            return result;
        }
        catch (IOException e) {
            throw new RuntimeException("Could not build pathconfig", e);
        }
    }

    private static class WatchRegistration {
        final ISourceLocation file;
        final Consumer<ISourceLocationChanged> callback;

        WatchRegistration(ISourceLocation file, Consumer<ISourceLocationChanged> callback) {
            this.file = file;
            this.callback = callback;
        }
    }

    private class PathConfigUpdater {
        private final Map<ISourceLocation, CachedPathConfig> currentPathConfigs;
        private final Map<ISourceLocation, List<WatchRegistration>> projectWatches;

        public PathConfigUpdater(Map<ISourceLocation, CachedPathConfig> currentPathConfigs) {
            this.currentPathConfigs = currentPathConfigs;
            this.projectWatches = new ConcurrentHashMap<>();
        }

        public void start() {
            scheduleRun();
        }

        // we detect changes to roots, and keep track of the last changed time
        // the thread will clear them if the time is longer than the timeout
        private final Map<ISourceLocation, Long> changedRoots = new ConcurrentHashMap<>();

        /**
         * Watch a single file. We keep track of the watch registrations so we can unwatch
         * these files when the project is closed.
         */
        private void watchFile(ISourceLocation projectRoot, ISourceLocation sourceFile) throws IOException {
            if (reg.exists(sourceFile)) {
                logger.info("Watching for modifications to {}", sourceFile);
                watchFileModifications(projectRoot, sourceFile);
            } else {
                logger.info("Watching for creation of {}", sourceFile);
                watchFileCreation(projectRoot, sourceFile);
            }
        }

        private void addToWatchList(ISourceLocation projectRoot, ISourceLocation sourceFile, Consumer<ISourceLocationChanged> callback) {
            var watchList = projectWatches.computeIfAbsent(projectRoot, root -> new CopyOnWriteArrayList<>());
            watchList.add(new WatchRegistration(sourceFile, callback));
        }

        private void removeFromWatchList(ISourceLocation projectRoot, ISourceLocation sourceFile, Consumer<ISourceLocationChanged> callback) {
            var watchList = projectWatches.computeIfAbsent(projectRoot, root -> new CopyOnWriteArrayList<>());
            watchList.remove(new WatchRegistration(sourceFile, callback));
        }

        private void watchFileCreation(ISourceLocation projectRoot, ISourceLocation sourceFile) throws IOException {
            AtomicReference<Consumer<ISourceLocationChanged>> callbackRef = new AtomicReference<>();
            Consumer<ISourceLocationChanged> callback = change -> {
                if (change.isCreated() && sourceFile.equals(change.getLocation())) {
                    translatedRoots.invalidateAll(); // If a manifest is added, project roots have changed
                    facts.clearProjectDiagnostics(projectRoot);
                    changedRoots.put(projectRoot, safeLastModified(sourceFile));
                    try {
                        watchFileModifications(projectRoot, sourceFile);
                        removeFromWatchList(projectRoot, sourceFile, callbackRef.get());
                    } catch (IOException e) {
                        logger.catching(e);
                    }
                }
            };
            callbackRef.set(callback);

            reg.watch(URIUtil.getParentLocation(sourceFile), false, callback);
            addToWatchList(projectRoot, sourceFile, callback);
        }

        private void watchFileModifications(ISourceLocation projectRoot, ISourceLocation sourceFile) throws IOException {
            Consumer<ISourceLocationChanged> callback = change -> {
                facts.clearProjectDiagnostics(projectRoot);
                if (change.isChanged()) {
                    changedRoots.put(projectRoot, safeLastModified(sourceFile));
                } else if (change.isDeleted()) {
                    translatedRoots.invalidateAll();  // If a manifest is added, project roots have changed
                    changedRoots.put(projectRoot, FileTime.from(Instant.now()).to(TimeUnit.NANOSECONDS));
                }
            };

            reg.watch(sourceFile, false, callback);
            addToWatchList(projectRoot, sourceFile, callback);
        }

        public void unregisterProject(ISourceLocation projectRoot) throws IOException {
            List<WatchRegistration> registrations = projectWatches.remove(projectRoot);
            if (registrations != null) {
                for (WatchRegistration registration : registrations) {
                    reg.unwatch(registration.file, false, registration.callback);
                }
            }
            diagnostics.clearDiagnostics(projectRoot);
        }

        private void scheduleRun() {
            CompletableFuture.delayedExecutor(1, TimeUnit.SECONDS, executor)
                .execute(this::run);
        }

        private void run() {
            try {
                List<ISourceLocation> stabilizedRoots = changedRoots.entrySet().stream()
                    .filter(e -> FileTime.from(Instant.now()).to(TimeUnit.NANOSECONDS) - e.getValue() >= UPDATE_DELAY)
                    .map(Entry::getKey)
                    .collect(Collectors.toList());

                try {
                    for (var root : stabilizedRoots) {
                        // right before we calculate the path config,
                        // we clear it from the list, as the path config calculation
                        // can take some time
                        changedRoots.remove(root);
                        currentPathConfigs.replace(root, actualBuild(root));
                    }
                } catch (Exception e) {
                    logger.error("Unexpected error while building PathConfigs", e) ;
                }

            } finally {
                scheduleRun();
            }
        }

        private CachedPathConfig actualBuild(ISourceLocation projectRoot) {
            var time = Instant.now();
            var compilerConfig = PathConfig.fromSourceProjectMemberRascalManifest(projectRoot, RascalConfigMode.COMPILER);
            var externalConfig = PathConfig.fromSourceProjectMemberRascalManifest(projectRoot, RascalConfigMode.INTERPRETER_EXTERNAL);

            var validateCompatibility = PomAnalyzer.calculateRascalAndLspCompatibility(PathConfig.getPomXmlLocation(projectRoot), rascal, executor);
            // Publish diagnostics in a background thread
            validateCompatibility.whenComplete((msgs, t) -> publishPathConfigDiagnostics(compilerConfig, msgs != null ? msgs : Collections.emptySet()));

            logger.debug("Path config (COMPILER) for {}: {}", projectRoot, compilerConfig);
            logger.debug("Path config (INTERPRETER_EXTERNAL) for {}: {}", projectRoot, externalConfig);

            return new CachedPathConfig(compilerConfig, externalConfig, time, validateCompatibility.thenApply(Set::isEmpty));
        }

        private void publishPathConfigDiagnostics(PathConfig pathConfig, Collection<IConstructor> compatibilityMessages) {
            var messages = IRascalValueFactory.getInstance().listWriter();
            messages.appendAll(pathConfig.getMessages());
            messages.appendAll(compatibilityMessages);
            diagnostics.publishDiagnostics(pathConfig.getProjectRoot(), messages.done(), Set.of("rsc"));
        }

    }

    private void registerMavenWatches(URIResolverRegistry reg, ISourceLocation projectRoot) throws IOException {
        var mainPom = URIUtil.getChildLocation(projectRoot, "pom.xml");
        updater.watchFile(projectRoot, mainPom);
        if (reg.exists(mainPom) && hasParentSection(reg, mainPom)) {
            var parentPom = URIUtil.getChildLocation(URIUtil.getParentLocation(projectRoot), "pom.xml");
            if (!mainPom.equals(parentPom)) {
                updater.watchFile(projectRoot, parentPom);
            }
        }
    }

    private static final Pattern detectParent = Pattern.compile("<\\s*parent\\s*>");

    private static boolean hasParentSection(URIResolverRegistry reg, ISourceLocation mainPom) {
        try (var pom = reg.getCharacterReader(mainPom)) {
            return detectParent.matcher(Prelude.consumeInputStream(pom)).find();
        }
        catch (IOException ignored) {
            return false;
        }
    }

    /**
     * Infers the root of the project that `member` is in.
     */
    public static ISourceLocation inferProjectRoot(ISourceLocation member) {
        ISourceLocation lastRoot = inferDeepestProjectRoot(member);
        ISourceLocation root;
        do {
            root = lastRoot;
            lastRoot = inferDeepestProjectRoot(URIUtil.getParentLocation(root));
        } while (!lastRoot.equals(URIUtil.getParentLocation(root)));
        return root;
    }

    /**
     * Infers the longest project root-like path that `member` is in. Might return a sub-directory of `target/`.
     */
    private static ISourceLocation inferDeepestProjectRoot(ISourceLocation member) {
        ISourceLocation current = member;
        URIResolverRegistry reg = URIResolverRegistry.getInstance();
        if (!reg.isDirectory(current)) {
            current = URIUtil.getParentLocation(current);
        }

        while (current != null && reg.exists(current) && reg.isDirectory(current)) {
            if (reg.exists(URIUtil.getChildLocation(current, "META-INF/RASCAL.MF"))) {
                return current;
            }
            var parent = URIUtil.getParentLocation(current);
            if (parent.equals(current)) {
                // we went all the way up to the root
                return reg.isDirectory(member) ? member : URIUtil.getParentLocation(member);
            }

            current = parent;
        }

        return current;
    }
}
