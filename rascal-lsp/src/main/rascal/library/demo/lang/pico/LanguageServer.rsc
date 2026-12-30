@license{
Copyright (c) 2018-2025, NWO-I CWI and Swat.engineering
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice,
this list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice,
this list of conditions and the following disclaimer in the documentation
and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
POSSIBILITY OF SUCH DAMAGE.
}
@synopsis{Demonstrates the API for defining and registering IDE language services for Programming Languages and Domain Specific Languages.}
@description{
The core functionality of this module is built upon these concepts:
* ((registerLanguage)) for enabling your language services for a given file extension _in the current IDE_.
* ((LanguageServer-Language)) is the data-type for defining a language, with meta-data for starting a new LSP server.
* A ((LanguageService)) is a specific feature for an IDE. Each service comes with one Rascal function that implements it.
}
module demo::lang::pico::LanguageServer

import util::LanguageServer;
import util::IDEServices;
import util::Formatters;
import ParseTree;
import util::ParseErrorRecovery;
import util::Reflective;
extend demo::lang::pico::Extensions;
import DateTime;
import IO;
import List;
import Location;
import String;

private Tree (str _input, loc _origin) picoParser(bool allowRecovery) {
    return ParseTree::parser(#start[Program], allowRecovery=allowRecovery, filters=allowRecovery ? {createParseErrorFilter(false)} : {});
}

@synopsis{A language server is simply a set of ((LanguageService))s.}
@description{
Each ((LanguageService)) for pico is implemented as a function.
Here we group all services such that the LSP server can link them
with the ((LanguageServer-Language)) definition later.
}
set[LanguageService] picoLanguageServer() = {
    parsing(picoParser(true), usesSpecialCaseHighlighting = false),
    documentSymbol(picoDocumentSymbolService),
    codeLens(picoCodeLenseService),
    execution(picoExecutionService),
    inlayHint(picoInlayHintService),
    definition(picoDefinitionService),
    // In Pico there is no separate concept of declaration: the definition of a variable is also its declaration.
    // For demo purposes we have still added support, mapping it on `picoDefinitionService`
    declaration(picoDefinitionService),
    typeDefinition(picoTypeDefinitionService),
    codeAction(picoCodeActionService),
    rename(picoRenamingService, prepareRenameService = picoRenamePreparingService),
    didRenameFiles(picoFileRenameService),
    selectionRange(picoSelectionRangeService),
    callHierarchy(picoPrepareCallHierarchy, picoCallsService),
    completion(picoCompletionService, additionalTriggerCharacters = ["="]),
    formatting(picoFormattingService),
    documentColor(picoColorService, picoColorPresentationService)
};

list[TextEdit] picoFormattingService([start[Program] prog], FormattingOptions opts)
    = treeEditFormatter(#start[Program], toBox, opts = opts)(prog);

default list[TextEdit] picoFormattingService([Tree selected, *_], FormattingOptions opts)
    = subTreeEditFormatter(#start[Program], toBox, opts = opts)(selected);

@synopsis{This set of contributions runs slower but provides more detail.}
@description{
((LanguageService))s can be registered asynchronously and incrementally,
such that quicky loaded features can be made available while slower to load
tools come in later.
}
set[LanguageService] picoLanguageServerSlowSummary() = {
    parsing(picoParser(true), usesSpecialCaseHighlighting = false),
    analysis(picoAnalysisService, providesImplementations = false),
    build(picoBuildService)
};

@synopsis{The documentSymbol service maps pico syntax trees to lists of DocumentSymbols.}
@description{
Here we list the symbols we want in the outline view, and which can be searched using
symbol search in the editor.
}
list[DocumentSymbol] picoDocumentSymbolService(start[Program] input)
  = [symbol("<input.src>", DocumentSymbolKind::\file(), input.src, children=[
      *[symbol("<var.id>", var is function ? \function() : \variable(), var.src) | /IdType var := input, var.id?]
  ])];

@synopsis{The analyzer maps pico syntax trees to error messages and references}
Summary picoAnalysisService(loc l, start[Program] input) = picoSummaryService(l, input, analyze());

@synopsis{The builder does a more thorough analysis then the analyzer, providing more detail}
Summary picoBuildService(loc l, start[Program] input) = picoSummaryService(l, input, build());

@synopsis{A simple "enum" data type for switching between analysis modes}
data PicoSummarizerMode
    = analyze()
    | build()
    ;

rel[DocumentSymbolKind, loc, Id, str] findDefinitions(Tree input, bool funcScope = false) {
    rel[DocumentSymbolKind, loc, Id, str] defs = {};
    top-down-break visit (input) {
        case var:(IdType) `<Id id>: <Type _>`: defs += <funcScope ? constant() : variable(), var.src, id, typeOf(var)>;
        case func:(IdType) `<Id id>(<{IdType ","}* args>): <Type _> := <Expression _>`: {
            defs += <function(), func.src, id, typeOf(func)>;
            defs += findDefinitions(args, funcScope = true);
        }
    }
    return defs;
}

@synopsis{Pico does not have type defs. We point to the name of the type instead so we can demo 'Go to Type Definition'}
rel[str, loc] findTypeDefinitions(Tree input) {
    rel[str, loc] typeDefs = {};
    top-down-break visit (input) {
        case (IdType) `<Id id>: <Type tp>`: typeDefs += <"<id>", tp.src>;
        case (IdType) `<Id id>(<{IdType ","}* args>): <Type tp> := <Expression _>`: {
            typeDefs += <"<id>", tp.src>;
            typeDefs += findTypeDefinitions(args);
        }
    }
    return typeDefs;
}

data Summary(
    rel[DocumentSymbolKind, loc, Id, str] definitionsByKind = {}
);

@synopsis{Translates a pico syntax tree to a model (Summary) of everything we need to know about the program in the IDE.}
Summary picoSummaryService(loc l, start[Program] input, PicoSummarizerMode mode) {
    Summary s = summary(l);

    // definitions of variables
    s.definitionsByKind = findDefinitions(input);
    typeDefs = findTypeDefinitions(input);

    rel[str, loc] defs = {<"<id>", d> | <d, id> <- s.definitionsByKind<1, 2>};

    // uses of identifiers
    rel[loc, str] uses = {<id.src, "<id>"> | /Id id := input, id notin s.definitionsByKind<2>};

    // documentation strings for identifier uses
    rel[loc, str] docs = {<var.src, "*variable* <var>"> | /IdType var := input};

    // Provide errors (cheap to compute) both in analyze mode and in build mode.
    s.messages += {<src, error("<id> is not defined", src, fixes=prepareNotDefinedFixes(src, defs))>
                  | <src, id> <- uses, id notin defs<0>};

    // "references" are links for loc to loc (from def to use)
    s.references += (uses o defs)<1,0>;

    // "definitions" are also links from loc to loc (from use to def)
    s.definitions += uses o defs;

    // Normally if a language has no distinction between declarations and definitions you would
    // leave declarations empty. We choose not to in this case for demo purposes.
    s.declarations = s.definitions;

    // "typeDefinitions" are also links from loc to loc (from use to type-def)
    s.typeDefinitions = uses o typeDefs;

    // "documentation" maps locations to strs
    s.documentation += (uses o defs) o docs;

    // Provide warnings (expensive to compute) only in build mode
    if (build() := mode) {
        rel[loc, str] asgn = {<id.src, "<id>"> | /Statement stmt := input, (Statement) `<Id id> := <Expression _>` := stmt};
        s.messages += {<src, warning("<id> is not assigned", src)> | <src, id, _> <- s.definitionsByKind[variable()], "<id>" notin asgn<1>};
    }

    return s;
}

@synopsis{Looks up the declaration for any variable}
@pitfalls{
In Pico there is no separate notion of definition: the definition of a variable is the same as its declaration.
}
set[loc] picoDefinitionService([*_, Id use, *_, start[Program] input]) = { def.src | /IdType def := input, use := def.id};

@synopsis{Looks up the type definition for any variable}
@pitfalls{
In Pico there are no type definitions. So we return the position of the type in the variable declaration instead.
}
set[loc] picoTypeDefinitionService([*_, Id use, *_, start[Program] input]) = { extractType(def).src | /IdType def := input, use := def.id};

// Extract the type from either a variable declaration or a function declaration
Type extractType((IdType) `<Id _> : <Type t>`) = t;
Type extractType((IdType) `<Id _> (<{ IdType "," }* _>): <Type t> := <Expression _>`) = t;

@synopsis{If a variable is not defined, we list a fix of fixes to replace it with a defined variable instead.}
list[CodeAction] prepareNotDefinedFixes(loc src,  rel[str, loc] defs)
    = [CodeAction::action(title="Change to <existing<0>>", edits=[changed(src.top, [replace(src, existing<0>)])]) | existing <- defs];

@synopsis{Finds a declaration that the cursor is on and proposes to remove it or add a TODO to it.}
list[CodeAction] picoCodeActionService([*_, IdType x, *_, start[Program] program])
    = [CodeAction::action(command=removeDecl(program, x, title="remove <x>"))];

default list[CodeAction] picoCodeActionService(Focus _focus) = [];

@synsopsis{Defines example commands that can be triggered by the user (from a code lens, from a diagnostic, or just from the cursor position)}
data Command
  = renameAtoB(start[Program] program)
  | removeDecl(start[Program] program, IdType toBeRemoved)
  ;

@synopsis{Adds an example lense to the entire program.}
lrel[loc,Command] picoCodeLenseService(start[Program] input)
    = [<input.src, renameAtoB(input, title="Rename variables a to b.")>];

@synopsis{Generates inlay hints that explain the type of each variable usage.}
list[InlayHint] picoInlayHintService(start[Program] input) {
    typeLookup = ( "<name>" : "<tp>" | /(IdType)`<Id name> : <Type tp>` := input);

    return [
        hint(name.src, " : <typeLookup["<name>"]>", \type(), atEnd = true)
        | /(Expression)`<Id name>` := input
        , "<name>" in typeLookup
    ];
}

@synopsis{Helper function to generate actual edit actions for the renameAtoB command}
list[DocumentEdit] getAtoBEdits(start[Program] input)
   = [changed(input.src.top, [replace(id.src, "b") | /id:(Id) `a` := input])];

@synopsis{Command handler for the renameAtoB command}
value picoExecutionService(renameAtoB(start[Program] input)) {
    applyDocumentsEdits(getAtoBEdits(input));
    return ("result": true);
}

@synopsis{Command handler for the removeDecl command}
value picoExecutionService(removeDecl(start[Program] program, IdType toBeRemoved)) {
    applyDocumentsEdits([changed(program.src.top, [replace(toBeRemoved.src, "")])]);
    return ("result": true);
}

@synopsis{Prepares the rename service by checking if the id can be renamed}
loc picoRenamePreparingService(Focus _:[Id id, *_]) {
    if ("<id>" == "fixed") {
        throw "Cannot rename id <id>";
    }
    return id.src;
}

@synopsis{Renaming service implementation, unhappy flow.}
tuple[list[DocumentEdit], set[Message]] picoRenamingService(Focus focus, "error") = <[], {error("Test of error detection during renaming.", focus[0].src.top)}>;

@synopsis{Renaming service implementation, happy flow.}
default tuple[list[DocumentEdit], set[Message]] picoRenamingService(Focus focus, str newName) = <[changed(focus[0].src.top, [
    replace(id.src, newName)
    | cursor := focus[0]
    , /Id id := focus[-1]
    , id := cursor
])], {}>;

@synposis{Handle renames of files in the IDE.}
tuple[list[DocumentEdit],set[Message]] picoFileRenameService(list[DocumentEdit] fileRenames) {
    // Iterate over fileRenames

    list[DocumentEdit] edits = [];
    for (renamed(loc from, loc to) <- fileRenames) {
        // Surely there is a better way to do this?
        toBegin = to[offset=0][length=0][begin=<1,0>][end=<1,0>];
        edits = edits + changed(to, [insertBefore(toBegin, "%% File moved from <from> to <to> at <now()>\n", separator="")]);
    }
    return <edits, {info("<size(edits)> moves succeeded!", |unknown:///|)}>;
}

list[loc] picoSelectionRangeService(Focus focus)
    = dup([t.src | t <- focus]);

list[CallHierarchyItem] picoPrepareCallHierarchy(Focus focus: [*_, e:(Expression) `<Id callId>(<{Expression ","}* _>)`, *_, start[Program] prog]) {
    s = picoSummaryService(prog.src.top, prog, analyze());
    return [ callHierarchyItem(prog, id, d, tp)
        | d <- s.definitions[callId.src]
        , <id, tp> <- s.definitionsByKind[function(), d]
    ];
}

list[CallHierarchyItem] picoPrepareCallHierarchy(Focus _: [*_, d:(IdType) `<Id _>(<{IdType ","}* _>): <Type _> := <Expression _>`, *_, start[Program] prog])
    = [callHierarchyItem(prog, d)];

default list[CallHierarchyItem] picoPrepareCallHierarchy(Focus _) = [];

CallHierarchyItem callHierarchyItem(start[Program] prog, Id id, loc decl, str tp)
    = callHierarchyItem("<id>", function(), decl, id.src, detail = tp, \data = \data(prog));

CallHierarchyItem callHierarchyItem(start[Program] prog, d:(IdType) `<Id id>(<{IdType ","}* _>): <Type _> := <Expression _>`)
    = callHierarchyItem("<id>", function(), d.src, id.src, detail = typeOf(d), \data = \data(prog));

data CallHierarchyData = \data(start[Program] prog);

str typeOf((IdType) `<Id _>: <Type t>`) = "<t>";

lrel[CallHierarchyItem, loc] picoCallsService(CallHierarchyItem ci, CallDirection dir) {
    s = picoSummaryService(ci.\data.prog.src.top, ci.\data.prog, analyze());
    calls = [];
    for (<d, id, t> <- s.definitionsByKind[function()]) {
        newItem = callHierarchyItem(ci.\data.prog, id, d, t);
        <caller, callee> = dir is incoming
            ? <newItem, ci>
            : <ci, newItem>
            ;
        for (use <- s.references[callee.src], isContainedIn(use, caller.src)) {
            calls += <newItem, use>;
        }
    };

    return calls;
}

list[CompletionItem] picoCompletionService(Focus focus, int cursorOffset, CompletionTrigger trigger) {
    t = focus[0];
    str prefix = "<t>"[..cursorOffset];
    cc = t.src.begin.column + cursorOffset;
    list[CompletionItem] items = [];

    isTypingId = false;
    try {
        if (prefix != "" && trim(prefix) == prefix) {
            parse(#Id, prefix);
            isTypingId = true;
        }
    } catch ParseError(_): {;}

    top-down-break visit (focus[-1]) {
        case IdType def: {
            name = "<def.id>";
            if (!isTypingId || startsWith(name, prefix)) {
                e = isTypingId && !trigger is character
                    ? completionEdit(t.src.begin.column, cc, t.src.end.column, name)
                    : completionEdit(cc, cc, cc, name);
                items += completionItem(def is function ? function() : variable(), e, name, labelDetail = ": <typeOf(def)>");
            }
        }
    }

    return sort(items, bool(CompletionItem i1, CompletionItem i2) {return i1.label < i2.label; });
}

@synopsis{Lookup all color strings in a Pico program. Color strings have two forms: "rgba(r,g,b,a)" or "#rrggbbaa"}
lrel[loc range, Color color] picoColorService(start[Program] prg) {
    result = [];
    for (/(Expression) `<String s>` := prg) {
        if (c := parseColorString("<s>"[1..-1])) {
            result += [<stripQuotes(s.src), c>];
        }
    }
    return result;
}

@synopsis{Return replacements for the two possible forms of a color}
lrel[str label, list[TextEdit] edits] picoColorPresentationService(loc range, rgbaColor(int r, int g, int b, int a)) {
    hex = "#<toHex(r)><toHex(g)><toHex(b)><toHex(a)>";
    rgba = "rgba(<r>,<g>,<b>,<a>)";
    return [
        <"Hex color: <hex>", [replace(range, hex)]>,
        <"RGBA color: <rgba>", [replace(range, rgba)]>
    ];
}

private Color parseColorString(str s) {
    if (/#[0-9a-fA-F]{6}/ := s) {
        digits = s[1..];
        return rgbaColor(fromHex(digits, 0, 2), fromHex(digits, 2, 4), fromHex(digits, 4, 6), fromHex(digits, 6, 8));
    }
    if (/rgba\([0-9]+,[0-9]+,[0-9]+,[0-9]+\)/ := s) {
        parts = split(",", s[5..-1]);
        return rgbaColor(toInt(trim(parts[0])), toInt(trim(parts[1])), toInt(trim(parts[2])), toInt(trim(parts[3])));
    }
    fail;
}

private int fromHex(str s, int from, int to) {
    return toInt(s[from..to], 16);
}

private str toHex(int n) {
  list[str] digits = ["0", "1", "2", "3", "4", "5", "6", "7",
                      "8", "9", "A", "B", "C", "D", "E", "F"];
  return digits[n / 16] + digits[n % 16];
}

private loc stripQuotes(loc l) {
  l.offset += 1;
  l.length -= 2;
  l.begin.column += 1;
  l.end.column -= 1;
  return l;
}

@synopsis{The main function registers the Pico language with the IDE}
@description{
Register the Pico language and the contributions that supply the IDE with features.

((registerLanguage)) is called twice here:
1. first for fast and cheap contributions
2. asynchronously for the full monty that loads slower

The `errorRecovery` parameter can be set to `true` to enable error recovery in the parser.
When enabled, all the contributions in this file will mostly work when parse errors are
present in the input because the contributions are written to be robust
in the presence of error trees. See ((util::LanguageServer)) for more details.
}
@benefits{
* You can run each contribution on an example in the terminal to test it first.
Any feedback (errors and exceptions) is faster and more clearly printed in the terminal.
}
void main() {
    pcfg = getProjectPathConfig(|project://rascal-lsp|, mode=interpreterExternal()); // Replace `rascal-lsp` with the name of the DSL project (`artifactId` in pom.xml)
    registerLanguage(
        language(
            pcfg,
            "Pico",
            {"pico", "pico-new"},
            "demo::lang::pico::LanguageServer",
            "picoLanguageServer"
        )
    );
    registerLanguage(
        language(
            pcfg,
            "Pico",
            {"pico", "pico-new"},
            "demo::lang::pico::LanguageServer",
            "picoLanguageServerSlowSummary"
        )
    );
}
