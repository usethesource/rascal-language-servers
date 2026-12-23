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

import { fail } from 'assert';
import { expect } from 'chai';
import * as fs from 'fs/promises';
import * as os from 'os';
import * as path from 'path';
import { InputBox, TextEditor, TreeItem, VSBrowser, ViewSection, WebDriver, Workbench, until } from 'vscode-extension-tester';
import { Delays, IDEOperations, ProtectedFiles, RascalREPL, TestWorkspace, captureOutput, getArtifactVersion, getOutput, ignoreFails, isLanguageLoading, matchPathConfig, printRascalOutputOnFailure, sleep } from './utils';

describe('IDE', function () {
    let browser: VSBrowser;
    let driver: WebDriver;
    let bench: Workbench;
    let ide: IDEOperations;
    let protectedFiles : ProtectedFiles;

    this.timeout(Delays.extremelySlow * 2);

    printRascalOutputOnFailure('Rascal MPL Language Server');

    before(async () => {
        const files = ProtectedFiles.protect(
            TestWorkspace.mainFile, TestWorkspace.libFile, TestWorkspace.libCallFile,
            TestWorkspace.manifest, TestWorkspace.importeeFile, TestWorkspace.importerFile
        );
        browser = VSBrowser.instance;
        driver = browser.driver;
        bench = new Workbench();
        await browser.waitForWorkbench();
        ide = new IDEOperations(browser);
        await ide.load();

        protectedFiles = await files;

        await makeSureRascalModulesAreLoaded();
    });

    beforeEach(async function () {
        if (this.test?.title) {
            await ide.screenshot("IDE-" + this.test?.title);
        }
        // make sure we always reset, so errors don't propagate (since sometimes an afterEach is not run)
        await protectedFiles.restore();
    });

    afterEach(async function () {
        if (this.test?.title) {
            await ide.screenshot("IDE-" + this.test?.title);
        }
        try {
            await ide.cleanup();
        }
        finally {
            await protectedFiles.restore();
        }

    });


    async function makeSureRascalModulesAreLoaded(delay = Delays.verySlow) {
        try {
            await ide.openModule(TestWorkspace.mainFile);
            let statusBarSeen = false;
            const checkRascalStatus = () => ignoreFails(isLanguageLoading(bench, "Rascal")());

            for (let tries = 0; tries < 10 && !statusBarSeen; tries++) {
                if (await checkRascalStatus()) {
                    statusBarSeen = true;
                    break;
                }
                await sleep(delay / 80);
            }

            if (statusBarSeen) {
                console.log("Waiting for startup of rascal core");
                for (let tries = 0; tries < 70; tries++) {
                    if (await checkRascalStatus() === false) {
                        return;
                    }
                    await sleep(delay / 80);
                }
                console.log("*** warning, loading rascal-core is still running, but we will continue anyway");
            }
        }
        finally {
            await ide.cleanup();
        }
    }

    it("has syntax highlighting and parsing errors", async function () {
        const editor = await ide.openModule(TestWorkspace.mainFile);
        await ide.hasSyntaxHighlighting(editor, Delays.slow);
        await editor.setTextAtLine(1, "this should not parse");
        await ide.hasErrorSquiggly(editor);
    }).retries(2);

    it("has syntax highlighting in untitled files", async function() {
        const editor = await ide.newUntitledFile(bench, driver);
        await editor.setText("module A");

        // Since the editor has no extension, set language to Rascal manually
        await bench.getStatusBar().openLanguageSelection();
        const input = await InputBox.create();
        await input.setText("rascalmpl");
        await input.selectQuickPick("Rascal MPL");

        await ide.hasSyntaxHighlighting(editor, Delays.slow);
    });

    it("uses the type checker shipped with the extension", async function () {
        const output = await getOutput("Rascal MPL Language Server", driver);
        const compilerOuput = output.split("Path config for").find(logs => logs.includes("Rascal compiler: Path configuration items:"));
        if (compilerOuput === undefined) {
            fail("No compiler path config found in logs");
        }
        const pcfg = matchPathConfig(compilerOuput);
        const isRascalJar = (j: string): boolean => j.includes("rascal.jar") || j.match(/org\/rascalmpl\/rascal\/rascal-.*\.jar/) !== undefined;

        const extRascal = pcfg.srcs.findIndex(p => p.includes("assets/jars/rascal.jar!/org/rascalmpl/compiler"));
        const otherRascal = pcfg.srcs.findIndex(isRascalJar);
        if (extRascal < 0 || (otherRascal > 0 && otherRascal < extRascal)) {
            fail("The type checker in use is not the version from the extension, but " + pcfg.srcs[otherRascal]);
        }
    });

    it("opens a REPL in the root of the project", async function () {
        const repl = await RascalREPL.startFor(TestWorkspace.libCallFile, ide, bench, driver);
        const root = await repl.getProjectRoot();
        await repl.terminate();

        expect(root).to.contain("test-project");
    });

    it("opens a REPL in the root of the library project", async function () {
        const repl = await RascalREPL.startFor(TestWorkspace.libFile, ide, bench, driver);
        const root = await repl.getProjectRoot();
        await repl.terminate();

        expect(root).to.contain("test-lib");
    });

    it("REPL uses the standard library from the project POM", async () => {
        // Find Rascal version in POM
        const pomRascalVersion = await getArtifactVersion("org.rascalmpl", "rascal", TestWorkspace.testProjectPom, false);

        // Query Rascal version from stdlib
        const repl = await RascalREPL.startFor(TestWorkspace.libCallFile, ide, bench, driver);
        await repl.execute("import IO;");
        await repl.execute("import util::Reflective;");
        await repl.execute("println(getRascalVersion());");

        expect(repl.lastOutput.replace("\nok", "")).is.equal(pomRascalVersion, "Stdlib version matches project POM version");
    });

    it("error recovery works", async function() {
        const editor = await ide.openModule(TestWorkspace.mainFile);
        await ide.hasSyntaxHighlighting(editor);
        // Introduce two parse errors
        await editor.setTextAtLine(2, "1 2 3");
        await editor.setTextAtLine(4, "1 2 3");
        await ide.hasRecoveredErrors(editor, 2, Delays.slow);
        await ide.hasSyntaxHighlighting(editor);
    });

    function triggerTypeChecker(editor: TextEditor, tplFile : string, waitForFinish = false) {
        return ide.triggerTypeChecker(editor, {tplFile : tplFile, waitForFinish: waitForFinish });
    }

    it("save runs type checker", async function () {
        const editor = await ide.openModule(TestWorkspace.mainFile);
        const output = await captureOutput("Rascal MPL Language Server", driver,
            () => triggerTypeChecker(editor, TestWorkspace.mainFileTpl, true));

        const pcfg = matchPathConfig(output);

        // Find Rascal version in POM
        const pomRascalVersion = await getArtifactVersion("org.rascalmpl", "rascal", TestWorkspace.testProjectPom);
        expect(pcfg.libs).to.include(`|mvn://org.rascalmpl--rascal--${pomRascalVersion}|`);
    });

    it("type checker runs on dependencies", async() => {
        const editor = await ide.openModule(TestWorkspace.libCallFile);
        await triggerTypeChecker(editor, TestWorkspace.libFileTpl, true);
    });

    it("go to definition works", async () => {
        const selectId = "fileName";

        const editor = await ide.openModule(TestWorkspace.mainFile);
        await triggerTypeChecker(editor, TestWorkspace.mainFileTpl, true);
        await editor.selectText("println");
        await bench.executeCommand("Go to Definition");
        const editorIO = await ide.findOpenEditor("IO.rsc", Delays.extremelySlow, "IO.rsc should be opened for println");

        // Warning: changes to `IO` might break the lookups/locations from here on.
        // Update the test expectations when this is the case.
        await editorIO.selectText(selectId, 6);
        const defLoc = await editorIO.getCoordinates();

        await editorIO.selectText(selectId, 7);
        const useLoc = await editorIO.getCoordinates();

        expect(useLoc).not.to.deep.equal(defLoc, "Expected cursor to be elsewhere - def and use location are equal");
        await bench.executeCommand("Go to Definition");
        await driver.wait(async () => {
            const jumpLoc = await editorIO.getCoordinates();
            return jumpLoc[0] === defLoc[0]                    // Jump to def line
                && jumpLoc[1] === defLoc[1] - selectId.length; // Jump to left side of def
        }, Delays.normal, "Expected cursor to jump to the definition");
    });

    it("go to definition works across projects", async () => {
        const editor = await ide.openModule(TestWorkspace.libCallFile);
        await triggerTypeChecker(editor, TestWorkspace.libCallFileTpl, true);
        await editor.selectText("fib");
        await bench.executeCommand("Go to Definition");
        await ide.findOpenEditor(path.basename(TestWorkspace.libFile), Delays.slow, "Lib.rsc should be opened for fib");
    });

    it("outline works", async () => {
        const editor = await ide.openModule(TestWorkspace.mainFile);
        await editor.setCursor(1,1);
        const explorer = await (await bench.getActivityBar().getViewControl("Explorer"))!.openView();
        const outline = await driver.wait(() => explorer.getContent().getSection("Outline"), Delays.normal) as ViewSection;
        await outline.expand();
        const mainItem = await driver.wait(async() => ignoreFails(outline.findItem("main()", 0)), Delays.slow, "Main function should show in the outline");
        await driver.wait(async () => {
            await driver.actions().doubleClick(mainItem!).perform();
            return (await editor.getCoordinates())[0] === 5;
        }, Delays.normal, "Cursor should have moved to line that contains the println function");
    });

    it ("rename works", async() => {
        const editor = await ide.openModule(TestWorkspace.libFile);
        await editor.setCursor(7, 15);

        // Before moving, check that Rascal is really loaded
        const checkRascalStatus = isLanguageLoading(bench, "Rascal");
        await driver.wait(async () => await ignoreFails(checkRascalStatus()) === false, Delays.extremelySlow, "Rascal evaluators have not finished loading");

        await ide.renameSymbol(editor, bench, "i");

        await driver.wait(() => (editor.isDirty()), Delays.extremelySlow, "Rename should have resulted in changes in the editor");

        const editorText = await editor.getText();
        expect(editorText).to.contain("int i");
        expect(editorText).to.contain("i < 2");
        expect(editorText).to.contain("i - 1");
        expect(editorText).to.contain("i -2");
    });

    it("renaming files works", async() => {
        const newDir = path.join(TestWorkspace.libProject, "src", "main", "rascal", "lib");
        await fs.mkdir(newDir, {recursive: true});

        // Open the lib file before moving it, so we have the editor ready to inspect afterwards
        const libFile = await ide.openModule(TestWorkspace.libFile);

        // Before moving, check that Rascal is really loaded
        const checkRascalStatus = isLanguageLoading(bench, "Rascal");
        await driver.wait(async () => await ignoreFails(checkRascalStatus()) === false, Delays.extremelySlow, "Rascal evaluators have not finished loading");

        await ide.moveFile("Lib.rsc", "lib", bench);

        await driver.wait(async() => {
            const text = await libFile.getText();
            return text.indexOf("module lib::Lib") !== -1;
        }, Delays.extremelySlow, "Module name should have changed to `lib::Lib`", Delays.normal);

        const callFile = await ide.openModule(TestWorkspace.libCallFile);
        await driver.wait(async() => {
            const text = await callFile.getText();
            return text.indexOf("import lib::Lib") !== -1;
        }, Delays.extremelySlow, "Import should have changed to `lib::Lib`", Delays.normal);

        await fs.rm(newDir, {recursive: true, force: true});
    });

    it("code actions work", async() => {
        const editor = await ide.openModule(TestWorkspace.libCallFile);
        await editor.setCursor(1,8); // in the module name

        try {
            await ide.triggerFirstCodeAction(editor, 'Add missing license header');
            await ide.assertLineBecomes(editor, 1, "@license{", "license header should have been added", Delays.extremelySlow);
        }
        finally {
            await ide.revertOpenChanges();
        }
    });

    it("editor contents used for open files", async() => {
        const importerEditor = await ide.openModule(TestWorkspace.importerFile);
        const importeeEditor = await ide.openModule(TestWorkspace.importeeFile);

        // Add type error
        await importeeEditor.setCursor(3, 1);
        await importeeEditor.typeText("public str foo;");
        await ide.openModule(TestWorkspace.importerFile);
        await ide.triggerTypeChecker(importerEditor, {waitForFinish : true});
        await ide.hasErrorSquiggly(importerEditor);

        // Remove type error (absence of error diagnostics is checked as part of the `cleanup` call in `afterEach`)
        await ide.openModule(TestWorkspace.importeeFile);
        await importeeEditor.setTextAtLine(3, "public int foo;");
        await ide.openModule(TestWorkspace.importerFile);
        await ide.triggerTypeChecker(importerEditor, {waitForFinish : true});
    });

    it("errors in manifest detected", async() => {
        const editor = await ide.openModule(TestWorkspace.manifest);
        await editor.setTextAtLine(2, "Project-Name: foobar");
        await editor.save();
        const element = await ide.hasErrorSquiggly(editor);
        await editor.setTextAtLine(2, "Project-Name: test-project");
        await editor.save();
        await driver.wait(until.stalenessOf(element), Delays.verySlow, "Error did not disappear");
    });

    it("anno quickfix works", async () => {
        const editor = await ide.openModule(TestWorkspace.importeeFile);
        await editor.setCursor(3, 1);
        await editor.typeText("data X = y();\nanno int X@old;\nint calc(X x) = x@old;");

        await ide.hasWarningSquiggly(editor, Delays.slow, "On a annotation we should have a warning that they are deprecated");

        await editor.setCursor(4,12); // at the `@old` part

        await ide.triggerFirstCodeAction(editor, "Upgrade all annotations");
        await ide.assertLineBecomes(editor, 4, "data X(int old = 0);", "annotations become a KW parameter", Delays.slow);
        await ide.assertLineBecomes(editor, 5, "int calc(X x) = x.old;", "annotation should become a field deref", Delays.fast);

        await ide.checkNoDiagnosticsAnymore();
    });

    it("check project works", async function () {
        // Context menu does not work on macOS
        if (os.type() === "Darwin") {
            this.skip();
        }
        // Fix type error to avoid a failing "after each" hook in CI
        const importeeEditor = await ide.openModule(TestWorkspace.importeeFile);
        await ide.openModule(TestWorkspace.importeeFile);
        await importeeEditor.setCursor(2, 1);
        await importeeEditor.typeText("public int foo;");

        const explorer = await (await bench.getActivityBar().getViewControl("Explorer"))!.openView();
        const workspace = await explorer.getContent().getSection("test (Workspace)");
        await workspace.expand();
        const projectRoot = <TreeItem> await workspace.findItem("test-project");
        await (await projectRoot!.openContextMenu()).select("Rascal: clean and check project");
        await driver.wait(() => ignoreFails(fs.stat(TestWorkspace.importerTpl)), Delays.verySlow, `${TestWorkspace.importerTpl} should exist by now`);
    });

    it("full file formatting works", async() => {
        const editor = await ide.openModule(TestWorkspace.uglyLibFile);
        await editor.setCursor(1, 1);

        try {
            await bench.executeCommand("editor.action.formatDocument");

            await driver.wait(() => (editor.isDirty()), Delays.normal, "Formatter should have resulted in changes in the editor");

            const editorText = await editor.getText();
            expect(editorText.split("\n").length > 5);
        }
        finally {
            await ide.revertOpenChanges();
        }
    });

    it("selection formatting works", async() => {
        const editor = await ide.openModule(TestWorkspace.uglyLibFile);

        try {
            await editor.setCursor(1, 34); // this is on the `if` keyword
            await bench.executeCommand("editor.action.formatSelection"); // should apply to a focus on the entire if statement

            await driver.wait(() => (editor.isDirty()), Delays.normal, "Formatter should have resulted in changes in the editor");

            const editorText = await editor.getText();
            // the rest of the file remains on one line, but the if-then is formatted
            expect(editorText.split("\n").length > 3);
        }
        finally {
            await ide.revertOpenChanges();
        }
    });

    it.only("open project files are not redirected to LSP in the REPL", async() => {
        await ide.openModule(TestWorkspace.importerFile);
        const repl = new RascalREPL(bench, driver);
        await repl.start();
        await repl.execute('import IO;');
        await repl.execute('resolveLocation(|project://test-project/src/main/rascal/Importer.rsc|)');
        expect(repl.lastOutput).not.matches(/lsp+file/);
    });
});
