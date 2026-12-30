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

import { InputBox, MarkerType, SideBarView, TextEditor, VSBrowser, WebDriver, WebView, Workbench } from 'vscode-extension-tester';
import { Delays, expectCompletions, getArtifactVersion, getOutput, IDEOperations, ignoreFails, printRascalOutputOnFailure, ProtectedFiles, RascalREPL, startsAndStopsLoading, TestWorkspace } from './utils';

import { expect } from 'chai';
import * as fs from 'fs/promises';
import { Suite } from 'mocha';
import * as path from 'path/posix';

function parameterizedDescribe(body: (this: Suite, errorRecovery: boolean) => void) {
    describe('DSL', function() { body.apply(this, [false]); });
    describe('DSL+recovery', function() { body.apply(this, [true]); });
}

parameterizedDescribe(function (errorRecovery: boolean) {
    let browser: VSBrowser;
    let driver: WebDriver;
    let bench: Workbench;
    let ide : IDEOperations;
    let repl: RascalREPL;
    let protectedFiles : ProtectedFiles;

    this.timeout(Delays.extremelySlow * 2);

    printRascalOutputOnFailure('Language Parametric Rascal Language Server');

    async function unloadPico() {
        await repl.execute('unregisterLanguage("Pico", {"pico", "pico-new"});');
    }

    async function loadPico() {
        await repl.execute("import testing::lang::pico::LanguageServer;", false, Delays.extremelySlow);
        const replExecuteMain = repl.execute(`register(errorRecovery=${errorRecovery});`); // we don't wait yet, because we might miss pico loading window
        await startsAndStopsLoading(driver, bench, "Pico");
        await replExecuteMain;
    }

    async function setParametricLanguage(editor: TextEditor) {
        await (await editor.getTab()).select();
        await bench.executeCommand("workbench.action.editor.changeLanguageMode");
        const inputBox = new InputBox();
        await inputBox.setText("parametric-rascalmpl");
        await inputBox.confirm();
    }

    before(async () => {
        browser = VSBrowser.instance;
        driver = browser.driver;
        bench = new Workbench();
        await ignoreFails(browser.waitForWorkbench());
        ide = new IDEOperations(browser);
        await ide.load();
        repl = await RascalREPL.startWithLSP(ide, bench, driver);
        await loadPico();
        protectedFiles = await ProtectedFiles.protect(TestWorkspace.picoFile);
    });

    after(async() => {
        await unloadPico();
        await repl.terminate();
    });

    beforeEach(async function () {
        if (this.test?.title) {
            await ide.screenshot(`DSL-${errorRecovery}-` + this.test?.title);
        }
    });

    afterEach(async function () {
        if (this.test?.title) {
            await ide.screenshot(`DSL-${errorRecovery}-`+ this.test?.title);
        }
        await ide.cleanup();
        await protectedFiles.restore();
    });

    it("has highlighting and parse errors", async function () {
        await ignoreFails(new Workbench().getEditorView().closeAllEditors());
        const editor = await ide.openModule(TestWorkspace.picoFile);
        await startsAndStopsLoading(driver, bench, "Pico", "generating a parser");
        await ide.hasSyntaxHighlighting(editor, Delays.slow);
        try {
            await editor.setTextAtLine(10, "b := ;");
            await ide.hasErrorSquiggly(editor, Delays.slow);
        } catch (e) {
            console.log(`Failed to trigger parse error: ${e}`);
            if (e instanceof Error) {
                console.log(e.stack);
            }
        } finally {
            await ide.revertOpenChanges();
        }
    }).retries(2);

    it("has highlighting and parse errors for second extension", async function () {
        const editor = await ide.openModule(TestWorkspace.picoNewFile);
        await ide.hasSyntaxHighlighting(editor);
        try {
            await editor.setTextAtLine(1, "");
            await ide.hasErrorSquiggly(editor, Delays.slow);
        } finally {
            await ide.revertOpenChanges();
        }
    });

    it("has syntax highlighting in documents without extension", async function () {
        const editor = await ide.newUntitledFile(bench, driver, 1);
        expect(editor).to.not.be.undefined;

        await setParametricLanguage(editor);

        await editor.setText(`begin
  declare
     a : natural;
  a := 2
end
`);
        await ide.hasSyntaxHighlighting(editor, Delays.slow);

        try {
            await editor.setTextAtLine(4, "  a := ");
            await ide.hasErrorSquiggly(editor, Delays.slow);
        } finally {
            await ide.revertOpenChanges();
        }
    }).retries(2);

    // ERROR RECOVERY ONLY
    if (errorRecovery) {
        it("error recovery works", async function () {
            const editor = await ide.openModule(TestWorkspace.picoNewFile);
            await ide.hasSyntaxHighlighting(editor);
            try {
                // Introduce two parse errors
                await editor.setTextAtLine(4, "n : x natural");
                await editor.setTextAtLine(9, "     a := x 2;");
                await ide.hasRecoveredErrors(editor, 2, Delays.slow);
                await ide.hasSyntaxHighlighting(editor);
            } finally {
                await ide.revertOpenChanges();
            }
        });

        it("completion by trigger character works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            try {
                await editor.setCursor(10, 10);
                await editor.typeText("  x :=");
                await expectCompletions(driver, editor, ["a", "b", "n", "x"]);
            }
            finally {
                await ide.revertOpenChanges();
            }
        });
    }

    it("call hierarchy works", async function() {
        const editor = await ide.openModule(TestWorkspace.picoCallsFile);

        const selectAndExecute = async(command: string) =>
            driver.wait(async () => {
                try {
                    await editor.selectText("multiply");
                    await bench.executeCommand(command);
                    return true;
                } catch (e) {
                    return false;
                }
            }, Delays.normal, `Should select 'multiply' and execute '${command}'`);

        await selectAndExecute("view.showCallHierarchy");
        await driver.wait(async () => (await new SideBarView().getTitlePart().getTitle()).toLowerCase().startsWith("references"), Delays.normal, "References panel should open.");

        await selectAndExecute("view.showIncomingCalls");
        await driver.wait(async () => {
            const outgoing = await ignoreFails(new SideBarView().getContent().getSection("Callers Of"));
            const items = await ignoreFails(outgoing?.getVisibleItems());
            return items?.length === 2;
        }, Delays.normal, "Call hierarchy should show `multiply` and its recursive call.");

        await selectAndExecute("view.showOutgoingCalls");
        await driver.wait(async () => {
            const incoming = await ignoreFails(new SideBarView().getContent().getSection("Calls From"));
            const items = await ignoreFails(incoming?.getVisibleItems());
            return items?.length === 3;
        }, Delays.normal, "Call hierarchy should show `multiply` and its two outgoing calls.");
    }).retries(2); // sometimes, this test cannot execute the call hierarchy commands

    it("completion works", async function() {
        const editor = await ide.openModule(TestWorkspace.picoFile);
        try {
            await editor.setTextAtLine(6, "     aa : natural;");

            await editor.setCursor(9, 4);
            await bench.executeCommand("editor.action.triggerSuggest"); // 'completion', typically triggered with Ctrl+Space
            await expectCompletions(driver, editor, ["a", "aa"]);
        }
        finally {
            await ide.revertOpenChanges();
        }
    });

    // NO ERROR RECOVERY ONLY
    if (!errorRecovery) {
        it("have inlay hints", async function () {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.hasSyntaxHighlighting(editor);
            await ide.hasInlayHint(editor);
        });

        it("change runs analyzer", async function () {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            try {
                await editor.setTextAtLine(10, "bzzz := 3;");
                await ide.hasErrorSquiggly(editor, Delays.slow);
            } finally {
                await ide.revertOpenChanges();
            }
        });

        it("save runs builder", async function () {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            const line10 = await editor.getTextAtLine(10);
            try {
                await editor.setTextAtLine(10, "bzzz := 3;");
                await editor.save();
                await ide.hasWarningSquiggly(editor, Delays.slow);
                await ide.hasErrorSquiggly(editor, Delays.slow);
            } finally {
                await editor.setTextAtLine(10, line10);
                await editor.save();
            }
        });

        it("go to definition works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.triggerTypeChecker(editor, {checkName: "Pico check"});
            await editor.selectText("x", 2);
            await bench.executeCommand("Go to Definition");
            await driver.wait(async ()=> (await editor.getCoordinates())[0] === 3, Delays.slow, "Cursor should have moved to line 3");
        });

        it("go to declaration works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.triggerTypeChecker(editor, {checkName: "Pico check"});
            await editor.selectText("x", 2);
            await bench.executeCommand("Go to Declaration");
            await driver.wait(async ()=> (await editor.getCoordinates())[0] === 3, Delays.slow, "Cursor should have moved to line 3");
        });

        it("go to type definition works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.triggerTypeChecker(editor, {checkName: "Pico check"});
            await editor.selectText("x", 2);
            await bench.executeCommand("Go to Type Declaration");
            await driver.wait(async ()=> (await editor.getCoordinates())[0] === 3, Delays.slow, "Cursor should have moved to line 3");
        });

        it("code lens works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.clickCodeLens(editor, "Rename variables a to b.", Delays.verySlow, "Rename lens should be available");
            await ide.assertLineBecomes(editor, 9, "b := 2;", "a variable should be changed to b");
        });

        it.only("document color works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoColorsFile);
            // The color service reports the hex and rgba colors in the file,
            // VS Code renders them as inline color decorations in front of the color literals, we expect two of them for colors.pico.
            await ide.hasColorDecoration(editor, 2, Delays.verySlow);
        });

        it.only("color presentation works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoColorsFile);
            const originalText = await editor.getText();
            try {
                // Select the whole hex color literal without the quotes, so the replacement yields a correct pico program,
                // then switch to the next presentation and check the file changed correctly
                await editor.selectText("#ff0000");
                await ide.openColorPicker(editor, Delays.verySlow, "Color picker should open for the hex color");
                await ide.selectNextColorPresentation(editor, Delays.verySlow, "Color presentation should be selectable");
                await driver.wait(async () => (await editor.getText()) !== originalText, Delays.verySlow, "File should have changed after changing the hex color presentation");
                const text1 = await editor.getText();
                expect(text1).to.contain('label := "rgba(255,0,0,0)"');

                // Do the same for the rgba color
                await editor.selectText("rgba(0,255,0,255)");
                await ide.openColorPicker(editor, Delays.verySlow, "Color picker should open for the rgba color");
                await ide.selectNextColorPresentation(editor, Delays.verySlow, "Color presentation should be selectable");
                await driver.wait(async () => (await editor.getText()) !== originalText, Delays.verySlow, "File should have changed after changing the rgba color presentation");
                const text2 = await editor.getText();
                expect(text2).to.contain('label2 := "#00FF00FF"');
            }
            finally {
                await ide.revertOpenChanges();
                // Re-open the editor: the revert may have closed it, making the old handle stale.
                const restored = await ide.openModule(TestWorkspace.picoColorsFile);
                expect(await restored.getText()).to.equal(originalText, "File should be restored to its original content");
            }
        });

        it("quick fix works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await editor.setTextAtLine(9, "  az := 2;");
            await editor.setCursor(9,3);                           // it's where the undeclared variable `az` is
            await ide.hasErrorSquiggly(editor, Delays.verySlow);   // just make sure there is indeed something to fix

            try {
                await ide.triggerFirstCodeAction(editor, 'Change to a');
                await ide.assertLineBecomes(editor, 9, "a := 2;", "a variable should be changed back to a", Delays.extremelySlow);
            }
            finally {
                await ide.revertOpenChanges();
            }
        });

        it("rename works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await editor.setCursor(5, 6);

            await ide.renameSymbol(editor, bench, "z");

            await driver.wait(() => (editor.isDirty()), Delays.extremelySlow, "Rename should have resulted in changes in the editor");

            const editorText = await editor.getText();
            expect(editorText).to.contain("z : natural");
            expect(editorText).to.contain("z := 2");
        });

        it("renaming files works", async function() {
            const newDir = path.join(TestWorkspace.testProject, "src", "main", "pico", "rename-test");
            await fs.rm(newDir, {recursive: true, force: true});
            const fromFile = path.join(newDir, "testing.pico");
            const toDir = path.join(newDir, "dest");
            await fs.mkdir(toDir, {recursive: true});

            const explorer = await (await bench.getActivityBar().getViewControl("Explorer"))!.openView();
            await bench.executeCommand("workbench.files.action.refreshFilesExplorer");
            const workspace = await explorer.getContent().getSection("test (Workspace)");
            await workspace.expand();

            await fs.copyFile(TestWorkspace.picoFile, fromFile);

            // Open the test file before moving it, so we have the editor ready to inspect afterwards
            const testFile = await ide.openModule(fromFile);

            await ide.moveFile("testing.pico", "dest", bench);

            await driver.wait(async() => {
                const text = await ignoreFails(testFile.getText());
                return text?.indexOf("%% File moved from") !== -1;
            }, Delays.extremelySlow, "Pico file should contain evidence of move", Delays.normal);

            await fs.rm(newDir, {recursive: true, force: true});
        });

        it("formatting full documents works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            const indentation = await editor.getIndentation();

            let whileLine = await editor.getLineOfText("while");
            let odLine = await editor.getLineOfText("od");
            expect(odLine).to.equal(whileLine, "While statement expected to be on single line");

            // Format the editor
            await bench.executeCommand("editor.action.formatDocument");
            await driver.wait(editor.isDirty(), Delays.fast, "Formatting should modify the file");

            whileLine = await editor.getLineOfText("while");
            odLine = await editor.getLineOfText("od");
            expect(odLine).to.be.greaterThan(whileLine, "While statement should be formatted over multiple lines");

            const expectedIndent = (indentation.label === "Spaces" ? ' '.repeat(indentation.value) : "\t");
            const whileText = await editor.getTextAtLine(whileLine);
            expect(whileText).to.equal(expectedIndent + whileText.trimStart(), "Statements should be indented according to editor setting");
        });

        it("formatting selection works", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            const whileText = await editor.getTextAtLine((await editor.getLineOfText("while")));

            // Select block of declarations
            await editor.moveCursor(3, 1);
            await bench.executeCommand("editor.action.smartSelect.expand");

            // Format the selection
            await bench.executeCommand("editor.action.formatSelection");
            await driver.wait(editor.isDirty(), Delays.fast, "Formatting should modify the file");

            const newWhileText = await editor.getTextAtLine(await editor.getLineOfText("while"));
            expect(newWhileText).to.equal(whileText, "While statement should not be formatted, since it was not selected");
        });

        it("serializes Rascal values as expected", async function() {
            const actualJsonUri = "rascal-vscode-test:///test.json";

            // Open an editor with a link to the virtual file, so we can use the `Open Link` command
            const linkEditor = await ide.newUntitledFile(bench, driver);
            await linkEditor.setText(actualJsonUri);
            await ide.hasLink(linkEditor);

            // Open the virtual file with the serialized JSON
            await bench.executeCommand("editor.action.openLink");
            const actualJson = await driver.wait(async () => {
                const editor = new TextEditor();
                const title = await ignoreFails(editor.getTitle());
                if (title === path.basename(actualJsonUri)) {
                    return await ignoreFails(editor.getText());
                }
                return undefined;
            }, Delays.normal, "Editor with JSON result should open");

            // Check JSON equivalence
            const expectedJson = await fs.readFile(path.join("src", "test", "vscode-suite", "resources", "expectation_ivalue-as-json.json"), {encoding: "utf8"});
            expect(JSON.parse(actualJson!)).to.deep.equal(JSON.parse(expectedJson));
        });

        it("browses interactively", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.clickCodeLens(editor, "Browse Rascal site");
            await driver.wait(async () => {
                const view = new WebView();
                return await ignoreFails(view.getTitle()) === "Rascal MPL";
            }, Delays.normal, "Browser for rascal-mpl.org should open");
        });

        it("opens editors", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            const initialTitle = await (await bench.getEditorView().getActiveTab())?.getTitle();
            await ide.clickCodeLens(editor, "Edit another file");
            await driver.wait(async () => {
                const currentTitle = await (await bench.getEditorView().getActiveTab())?.getTitle();
                return currentTitle !== initialTitle;
            }, Delays.normal, "Another editor should open");
        });

        it("(un)registers diagnostics", async function() {
            const bench = new Workbench();
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.clickCodeLens(editor, "Register TODO");
            await driver.wait(async () => {
                const bottomBar = bench.getBottomBar();
                const problemsView = await bottomBar.openProblemsView();
                const markers = await problemsView.getAllVisibleMarkers(MarkerType.Any);
                const labels = await Promise.all(markers.map(async m => await m.getLabel()));
                return labels.includes("TODO");
            }, Delays.slow, "TODO should be registered");

            await ignoreFails(bench.getBottomBar().closePanel());
            await ide.clickCodeLens(editor, "Unregister TODO");
            await driver.wait(async () => {
                const bottomBar = bench.getBottomBar();
                const problemsView = await bottomBar.openProblemsView();
                const markers = await problemsView.getAllVisibleMarkers(MarkerType.Any);
                const labels = await Promise.all(markers.map(async m => await m.getLabel()));
                return !labels.includes("TODO");
            }, Delays.slow, "TODO should be unregistered");
        });

        it("shows messages", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.clickCodeLens(editor, "Show warning");
            await driver.wait(async () => {
                const contents = await getOutput("Language Parametric Rascal Language Server", driver);
                return contents.split("\n")[-1]?.indexOf(": Test warning") !== -1;
            }, Delays.normal, "Test warning dialog should show");
        });

        it("logs messages", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.clickCodeLens(editor, "Show warning");
            await driver.wait(async () => {
                const contents = await getOutput("Language Parametric Rascal Language Server", driver);
                return contents.split("\n")[-1]?.indexOf(": LOG Test warning") !== -1;
            }, Delays.normal, "Line should be logged");
        });

        it("shows interactive content", async function() {
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.clickCodeLens(editor, "Show some text");
            await driver.wait(async () => {
                return "*static content*" === await (await bench.getEditorView().getActiveTab())?.getTitle();
            }, Delays.normal, "Static content should be shown");
        });

        it("updates open editors on registration", async function() {
            await unloadPico();

            const editor = await ide.openModule(TestWorkspace.picoFile);
            await setParametricLanguage(editor);

            await loadPico();

            // Dynamically registered capability
            await ide.hasSyntaxHighlighting(editor, Delays.slow);
        });

        it("uses the standard library from the POM", async function () {
            // Find Rascal version in POM
            const pomRascalVersion = await getArtifactVersion("org.rascalmpl", "rascal", TestWorkspace.testProjectPom, false);

            // Query Rascal version from stdlib
            const editor = await ide.openModule(TestWorkspace.picoFile);
            await ide.clickCodeLens(editor, "Show Rascal version");
            const versionLine = await driver.wait(async () => {
                const contents = await getOutput("Language Parametric Rascal Language Server", driver);
                const lines = contents.split("\n");
                return lines.find(l => l.indexOf("[INFO] Rascal standard library") !== -1);
            }, Delays.normal, "Version should be logged");

            const loggedVersion = versionLine?.split("version: ")[1]?.trim();
            expect(loggedVersion).to.equal(pomRascalVersion);
        });
    }
});
