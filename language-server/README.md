<!-- (c) https://github.com/MontiCore/monticore -->
# SysML v2 Syntax Support

Editor-agnostic, state-of-the-art syntax support for SysML v2 textual notation.
Provides contextual syntax highlighting of keywords, auto-completion, navigation
between usages and definitions, error reporting, and hints.

This tool build's on [Microsoft's Language Server Protocol (LSP)][lsp], a
protocol that's used between an editor or IDE and a language server that
provides language features like auto complete, go to definition, find all
references etc. Our language server is automatically generated from our [SysML
v2 language implementation][language] via the MontiCore Language Server
Generator (MCLSG).

Compared to the [pilot implementation's syntax support][sst], our implementation
* **is editor-agnostic**, i.e., any editor supporting the Language Server
  Protocol can connect to our server to provide rich syntax support.
* **provides a single implementation** usable across different editor, no need
  for re-implementation for each editor/IDE.
* **enabled the most advanced analytics**, contextual highlighting,
  expression support, and is fully extendable. No need to define non-contextual
  keyword-lists or give up go-to-definition and contextual hints.

[lsp]: https://microsoft.github.io/language-server-protocol/
[language]: ../language/README.md
[sst]: https://github.com/Systems-Modeling/SysML-v2-Pilot-Implementation/tree/master/tool-support/syntax-highlighting

## Download and Usage

You can use our language server with any LSP-compatible editor or IDE. Try out
installing our integrated **VSCode Plugin** to get going the fastest:

### Running with the installed extension

1. Install [VS Code](https://code.visualstudio.com/) and Java (JDK 17 recommended). Make sure `java` is available on your `PATH`.
2. [**Download** the latest version][download].
3. Install the downloaded VSIX file by dragging it into the Extensions view in VS Code, or select `Install from VSIX...` from the Extensions view menu.
4. Make sure `lsp.sysmlv2.useRunningServer` is disabled (the default) and `SYSMLV2_LSP_PORT` is not set.
5. Create or open a `.sysml` file in VS Code. The extension starts the Language Server automatically.

![showcase](../doc/showcase.png)

[download]: https://nexus.se.rwth-aachen.de/content/groups/public/de/monticore/lang/sysml_v2/language-server/7.8.124/language-server-7.8.124-vscode.vsix

### Running with an existing Language Server

1. Install the SysMLv2 VS Code extension as described above.
2. Enable `lsp.sysmlv2.useRunningServer` in the VS Code settings and set `lsp.sysmlv2.runningServerPort` to the desired port (default: 3000). Close VS Code before starting the server.
3. Start the Language Server from a terminal:
   ```sh
   java -jar "<path-to-language-server.jar>" --socket -port 3000
   ```
   A Language Server JAR is included in the `bin` folder of the installed extension (typically under `~/.vscode/extensions/`). Alternatively, you can use a compatible Language Server JAR from another location, for example `language-server/target/libs/` if you have built the project yourself. Use the same port as in the VS Code settings and make sure `SYSMLV2_LSP_PORT` is not set.
4. Wait for the message `Waiting for connection from client`.
5. Open VS Code and open a `.sysml` file. The extension connects to the running server.

## Contributing

Find [known issues][issues] and more explanations on [how to develop for this
project **here**][devs].

## Known Issues

| Method                                                                 | does it work?         | notes                                                                                                                                                    |
|------------------------------------------------------------------------|-----------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------|
| Installing the plugin and running it alone                             | yes                   | Works as intended                                                                                                                                        |
| Running the plugin alone without installing it                         | yes                   | Works as intended                                                                                                                                        |
| Installing the plugin and running the server seperately                | yes                   | Works as intended                                                                                                                                        |
| Running the plugin and server seperately without installing the plugin | yes                   | Works as intended with `useRunningServer` enabled.                                                                                                       |
| Executing the gradle task 'runSysMLv2VscodePluginAttached'             | yes                   | Starts the language server and VS Code.                                                                                                                  |

If VS Code opens an empty file named `example`, open a `.sysml` file in the new window yourself to test the language server.

## For Developers

### Prerequisites

1. Install Java (JDK 17 recommended), [Node.js](https://nodejs.org/) with npm, and [VS Code](https://code.visualstudio.com/).
2. Make sure `java`, `npm` and `code` are available on your `PATH`.
3. Clone the SysMLv2 repository and open its root directory.

### Running with the Gradle task `runSysMLv2VscodePluginAttached`

1. Execute the Gradle task `:language-server:runSysMLv2VscodePluginAttached` from your IDE or from the repository root:
   ```sh
   ./gradlew :language-server:runSysMLv2VscodePluginAttached
   ```
   On Windows, use `gradlew.bat` instead of `gradlew`.
2. The task builds the extension, starts the Language Server and opens VS Code. No extension installation is required.
3. Open a `.sysml` file in the new VS Code window to test the Language Server. The Gradle task remains running while the server is active.

### Running or debugging the extension with F5

1. Execute the Gradle task `buildSysMLv2VscodePlugin` in the `language-server` module (`other` category).
2. Open `language-server/target/generated-sources/SysMLv2/plugins/sysmlv2-vscode-plugin/` in VS Code. The extension does not need to be installed.
3. Choose how to start the Language Server:
   * **Automatically:** Disable `lsp.sysmlv2.useRunningServer` and make sure `SYSMLV2_LSP_PORT` is not set.
   * **Separately:** Enable `lsp.sysmlv2.useRunningServer`, set `lsp.sysmlv2.runningServerPort` (default: 3000), and start the server before launching the extension. You can use the JAR command described above or run [`LanguageServerCLI`](src/main/java/de/monticore/lang/sysmlv2/_lsp/LanguageServerCLI.java) in IntelliJ with the program arguments `--socket -port 3000`. Make sure `SYSMLV2_LSP_PORT` is not set.
4. Press F5 (Run Extension) in VS Code to open the Extension Development Host.
5. Open a `.sysml` file in the new window and check the syntax highlighting and diagnostics.

If you restart the Extension Development Host while using a separately started server, restart that server as well.

## Troubleshooting

### Cause: Port already in use

If the Language Server reports `Address already in use` or a `BindException`, stop the process using the selected port or choose another port and update the client configuration accordingly when starting the server manually.

### Cause: Crash during the Indexing Process
When the Language Server starts, the `indexing process` processes all SysML
documents in the workspace (currently open folder). For the parsed documents,
resulting symbols and `ArtifactScopes` are created. Only after these objects are
created is the link between the processed files and the corresponding `ArtifactScopes`
registered in the `DocumentManager` during `postprocessing()`. If an error interrupts
indexing before `postprocessing()` is reached, an inconsistent state arises:
1. The symbols and `ArtifactScopes` already created remain in the `GlobalScope`.
2. The `DocumentManager` lacks the link to these scopes for the respective file.

Since the server does not crash immediately (`failQuick(false)`), it appears
stable. However, when the same files are accessed later through LSP actions like
`didOpen` or `didChange` (which trigger `updateAllDocumentInformation`), the
server checks the `DocumentManager`, finds no registered scope, and creates a
*new* `ArtifactScope`. This new scope also adds its symbols to the
`GlobalScope`. And Because the old symbols were never deleted, the resolver
now finds two identical matches for the same name, leading to the exception
`ResolvedSeveralEntriesForSymbolException: 0xA4095 Found 2 symbols`.

> **Note:** The `indexing process` and `postprocessing()` logic is located in the
> generated file `SysMLv2DocumentInformationProvider.java`.

### Identification: Breakpoints and Logs
To identify this issue, verify whether the indexing process successfully reaches
`postprocessing()` during the initial startup. Setting a breakpoint at
`postprocessing()` alone is not enough, as it might be triggered later by a
`didOpen` event after the indexer has already failed.

You should ensure that postprocessing occurs within the **same execution frame**
as the original startup indexing. This can be verified by inspecting the stack
frame in the debugger or by adding print statements to
`createAllDocumentInformation` and `postprocessing()`.

**Helpful Checkpoints:**
* Are all workspace documents being parsed?
* Is an `ArtifactScope` being created for each document?
* Is `postprocessing()` reached in the same frame as the indexer, or only
  later through `didOpen`, CoCos, etc.?
* Are different AST elements or `ArtifactScopes` (different ID codes, same
  source) being created for the same model?

If multiple AST IDs or duplicate symbols appear for the same file, failed
indexing is likely the cause.

### Solution: Prevent the Crash
The solution is to prevent the crash during indexing and ensure no unregistered
intermediate state remains. The fix depends on the specific error. For example,
if a model requires a data type not loaded in `prepareGlobalScope`, it might
lead to a `get()` on an `Optional.empty()`. Ensure all required symbols are
available in the `GlobalScope` before indexing starts.
