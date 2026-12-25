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
import * as vscode from 'vscode';
import { Diagnostic, Position, Range } from 'vscode';
import { RASCAL_LANGUAGE_ID } from '../Identifiers';
import { buildMFChildPath, FixMFErrors, isRascalProject, MF_FILE, RascalMFValidator } from './RascalMFValidator';

const FIRST_WORD = new Range(new Position(0,0), new Position(0,0));
const EXPLAIN_PROBLEM = "this reduces Rascal's capabilities for typechecking or executing this module.";

export class RascalProjectValidator implements vscode.Disposable {
    private readonly toDispose: vscode.Disposable[] = [];
    private readonly diagnostics: vscode.DiagnosticCollection;
    private readonly rascalMFValidator: RascalMFValidator;

    constructor(private readonly log: vscode.LogOutputChannel) {
        this.diagnostics = vscode.languages.createDiagnosticCollection("Rascal Project Diagnostics");
        this.toDispose.push(this.diagnostics);
        this.rascalMFValidator = new RascalMFValidator(this.diagnostics);
        this.toDispose.push(this.rascalMFValidator);

        vscode.workspace.onDidOpenTextDocument(this.validate, this, this.toDispose);
        vscode.workspace.onDidCloseTextDocument(this.closeFile, this, this.toDispose);

        // any new project should be checked
        vscode.workspace.onDidChangeWorkspaceFolders(async ws => {
            for (const added of ws.added) {
                if (await isRascalProject(added.uri)) {
                    void this.rascalMFValidator.verifyRascalMF(buildMFChildPath(added.uri));
                }
            }
            for (const rem of ws.removed) {
                // clear messages of things no longer in the workspace
                this.diagnostics.delete(buildMFChildPath(rem.uri));
            }
        }, this, this.toDispose);

        // also at the start, check the already opened folders
        for (const openProject of vscode.workspace.workspaceFolders || []) {
            void this.rascalMFValidator.verifyRascalMF(buildMFChildPath(openProject.uri));
        }

        // all changed files should be checked on save (for example a git pull)
        // we use the filesystem watcher since a user might not have the RASCAL.MF open, but we still want to warn them
        // note that warnings/errors are only cleared at a save
        const watcher = vscode.workspace.createFileSystemWatcher(`**/{${MF_FILE},pom.xml}`, false, false, false);
        this.toDispose.push(watcher);
        watcher.onDidCreate(this.validateProjects, this, this.toDispose);
        watcher.onDidChange(this.validateProjects, this, this.toDispose);
        watcher.onDidDelete(async e => { await this.validateAllOpenEditors(); this.diagnostics.delete(e); }, this, this.toDispose);

        this.toDispose.push(
            vscode.languages.registerCodeActionsProvider(
                {pattern: "**/" + MF_FILE},
                new FixMFErrors()
            )
        );

        void this.validateAllOpenEditors();
    }

    private async validateProjects(file: vscode.Uri) {
        await this.validateAllOpenEditors();
        await this.rascalMFValidator.verifyRascalMF(file);
    }

    async validateAllOpenEditors() {
        await Promise.all(vscode.window.tabGroups.all
            .flatMap(t => t.tabs)
            .map(async (tab) => {
                if (tab.input instanceof vscode.TabInputText) {
                    try {
                        const document = await vscode.workspace.openTextDocument((<vscode.TabInputText>tab.input).uri);
                        await this.validate(document);
                    } catch (e) {
                        this.log.debug("Swallowing: ", e);
                    }
                }
            }));
    }

    async validate(e: vscode.TextDocument) {
        if (e.languageId !== RASCAL_LANGUAGE_ID) {
            return;
        }
        const folder = vscode.workspace.getWorkspaceFolder(e.uri);
        const messages: Diagnostic[] = [];
        if (!folder) {
            if (e.uri.scheme === 'file') {
                // we do not want this report on non-file locations, as they are most likely virtual (coming from jars etc)
                messages.push(new Diagnostic(
                    FIRST_WORD,
                    "This Rascal file is not part of a project opened in this VS Code window, " + EXPLAIN_PROBLEM,
                    vscode.DiagnosticSeverity.Warning
                ));
            }
        }
        this.diagnostics.set(e.uri, messages);
    }

    closeFile(e: vscode.TextDocument) {
        if (e.languageId === RASCAL_LANGUAGE_ID) {
            // clear all warnings for close files, to not bother the user more than needed.
            this.diagnostics.delete(e.uri);
        }
    }

    dispose() {
        vscode.Disposable.from(...this.toDispose).dispose();
    }
}

