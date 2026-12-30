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
package org.rascalmpl.vscode.lsp.parametric.model;

/**
 * Models util::LanguageServer ADTs and their fields
 */
public class RascalADTs {
    private RascalADTs() {}
    public static class LanguageContributions {
        private LanguageContributions () {}

        public static final String PARSING = "parsing";
        public static final String ANALYSIS = "analysis";
        public static final String BUILD = "build";
        public static final String DOCUMENT_SYMBOL = "documentSymbol";
        public static final String CODE_LENS = "codeLens";
        public static final String INLAY_HINT = "inlayHint";
        public static final String RENAME = "rename";
        public static final String EXECUTION = "execution";
        public static final String HOVER = "hover";
        public static final String DEFINITION = "definition";
        public static final String DECLARATION = "declaration";
        public static final String TYPE_DEFINITION = "typeDefinition";
        public static final String REFERENCES = "references";
        public static final String IMPLEMENTATION = "implementation";
        public static final String CODE_ACTION = "codeAction";
        public static final String SELECTION_RANGE = "selectionRange";
        public static final String CALL_HIERARCHY = "callHierarchy";
        public static final String COMPLETION = "completion";
        public static final String COMPLETION_TRIGGER_CHARACTERS = "additionalTriggerCharacters";
        public static final String FORMATTING = "formatting";
        public static final String DOCUMENT_COLOR = "documentColor";

        public static final String RENAME_SERVICE = "renameService";
        public static final String PREPARE_RENAME_SERVICE = "prepareRenameService";
        public static final String DID_RENAME_FILES = "didRenameFiles";

        public static class Parameters {
            private Parameters() {}

            public static final String USES_SPECIAL_CASE_HIGHLIGHTING = "usesSpecialCaseHighlighting";

            public static final String PROVIDES_HOVERS = "providesHovers";
            public static final String PROVIDES_DEFINITIONS = "providesDefinitions";
            public static final String PROVIDES_DECLARATIONS = "providesDeclarations";
            public static final String PROVIDES_TYPE_DEFINITIONS = "providesTypeDefinitions";
            public static final String PROVIDES_REFERENCES = "providesReferences";
            public static final String PROVIDES_IMPLEMENTATIONS = "providesImplementations";
        }
    }

    public static class SummaryFields {
        private SummaryFields() {}

        public static final String DEPRECATED_DOCUMENTATION = "documentation";

        public static final String HOVERS = "hovers";
        public static final String DEFINITIONS = "definitions";
        public static final String DECLARATIONS = "declarations";
        public static final String TYPE_DEFINITIONS = "typeDefinitions";
        public static final String REFERENCES = "references";
        public static final String IMPLEMENTATIONS = "implementations";
    }

    public static class CommandFields {
        private CommandFields() {}

        public static final String TITLE = "title";
    }

    public static class CodeActionFields {
        private CodeActionFields() { }

        public static final String EDITS = "edits";
        public static final String COMMAND = "command";
        public static final String TITLE = "title";
        public static final String KIND = "kind";
    }

    public static class CallHierarchyFields {
        private CallHierarchyFields() { }

        public static final String NAME = "name";
        public static final String KIND = "kind";
        public static final String DEFINITION = "src";
        public static final String SELECTION = "selection";
        public static final String TAGS = "tags";
        public static final String DETAIL = "detail";
        public static final String DATA = "data";
    }

    public static class CompletionFields {
        private CompletionFields() { }

        public static final String INVOKED = "invoked";
        public static final String TRIGGER = "trigger";
        public static final String CHARACTER = "character";

        public static final String KIND = "kind";
        public static final String EDIT = "edit";
        public static final String LABEL = "label";
        public static final String LABEL_DETAIL = "labelDetail";
        public static final String LABEL_DESCRIPTION = "labelDescription";
        public static final String DETAIL = "detail";
        public static final String DOCUMENTATION = "documentation";
        public static final String SORT_TEXT = "sortText";
        public static final String FILTER_TEXT = "filterText";
        public static final String DEPRECATED = "deprecated";
        public static final String PRESELECT = "preselect";
        public static final String COMMIT_CHARACTERS = "commitCharacters";
        public static final String ADDITIONAL_CHANGES = "additionalChanges";
        public static final String COMMAND = "command";

        public static final String NEW_TEXT = "newText";
        public static final String START_COLUMN = "startColumn";
        public static final String INSERT_END_COLUMN = "insertEndColumn";
        public static final String REPLACE_END_COLUMN = "replaceEndColumn";
        public static final String SNIPPET = "snippet";
    }

    public static class FileSystemChangeFields {
        private FileSystemChangeFields() { }

        public static final String CREATED = "created";
        public static final String RENAMED = "renamed";
        public static final String REMOVED = "removed";
        public static final String CHANGED = "changed";

        public static final String FILE = "file";
        public static final String FROM = "from";
        public static final String TO = "to";
        public static final String EDITS = "edits";
    }

    public static class TextEditFields {
        private TextEditFields() { }

        public static final String RANGE = "range";
        public static final String REPLACEMENT = "replacement";
        public static final String LABEL = "label";
        public static final String DESCRIPTION = "description";
        public static final String NEEDS_CONFIRMATION = "needsConfirmation";
    }

    public static class ColorFields {
        private ColorFields() { }

        // Fields of the tuple produced by the `colorService` (`lrel[loc range, Color color]`)
        public static final String RANGE = "range";
        public static final String COLOR = "color";

        // Fields of the tuple produced by the `colorPresentationService` (`lrel[str label, list[TextEdit] edits]`)
        public static final String LABEL = "label";
        public static final String EDITS = "edits";

        // Fields of the `Color = rgbaColor(int r, int g, int b, int a)` constructor
        public static final String RGBA_COLOR = "rgbaColor";
        public static final String R = "r";
        public static final String G = "g";
        public static final String B = "b";
        public static final String A = "a";
    }
}
