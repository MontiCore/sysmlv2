/* (c) https://github.com/MontiCore/monticore */
package de.monticore.lang.kerml;

import de.monticore.lang.kerml._ast.ASTKerMLModel;
import de.monticore.lang.kerml._symboltable.IKerMLArtifactScope;
import de.monticore.lang.kerml._symboltable.KerMLSymbols2Json;
import de.monticore.lang.kermlelements._symboltable.IKerMLElementsScope;
import de.monticore.lang.kermlelements._symboltable.KerMLPackageSymbol;
import de.se_rwth.commons.logging.Log;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.ParseException;

/** Command line interface for parsing KerML models and exporting their types. */
public class KerMLTool extends KerMLToolTOP {

  @Override
  public void init() {
    super.init();
    KerMLTypeCheck3.init();
  }

  @Override
  public void run(String[] args) {
    init();
    var options = initOptions();
    try {
      var cmd = new DefaultParser().parse(options, args);
      if (cmd.hasOption("help")) {
        printHelp(options);
      } else if (cmd.hasOption("version")) {
        printVersion();
      } else if (!cmd.hasOption("input")) {
        Log.error("No KerML input file specified. Use -i <file>.");
      } else {
        var model = parse(cmd.getOptionValue("input"));
        if (model == null) {
          return;
        }
        var scope = createSymbolTable(model);
        if (cmd.hasOption("symboltable")) {
          completeSymbolTable(model);
          storeSymbols(scope, cmd.getOptionValue("symboltable"));
        }
      }
    } catch (ParseException e) {
      Log.error("Could not process KerMLTool parameters: " + e.getMessage());
    }
  }

  @Override
  public void completeSymbolTable(ASTKerMLModel node) {
    var traverser = KerMLMill.traverser();
    traverser.add4KerMLElements(new KerMLTypesCompleter());
    // Visiting artifact scope _and_ the AST requires two calls
    if (node.getEnclosingScope() != null) {
      node.getEnclosingScope().accept(traverser);
    }
    node.accept(traverser);
  }

  @Override
  public void storeSymbols(IKerMLArtifactScope scope, String path) {
    var exportScope = KerMLMill.artifactScope();
    if (scope.isPresentName()) {
      exportScope.setName(scope.getName());
    }
    exportScope.setPackageName(scope.getPackageName());
    exportDatatypes(scope, exportScope);
    new KerMLSymbols2Json().store(exportScope, path);
  }

  private void exportDatatypes(IKerMLElementsScope source, IKerMLElementsScope target) {
    for (var datatype : source.getLocalDatatypeSymbols()) {
      var type = new Datatype2TypeSymbolAdapter(datatype);
      type.setFullName(datatype.getFullName());
      type.setPackageName(datatype.getPackageName());
      target.add(type);
    }

    for (var child : source.getSubScopes()) {
      var childTarget = target;
      if (child.isPresentSpanningSymbol()
          && child.getSpanningSymbol() instanceof KerMLPackageSymbol) {
        var sourcePackage = (KerMLPackageSymbol) child.getSpanningSymbol();
        childTarget = KerMLMill.scope();
        var exportedPackage = KerMLMill.kerMLPackageSymbolBuilder()
            .setName(sourcePackage.getName())
            .setFullName(sourcePackage.getFullName())
            .setPackageName(sourcePackage.getPackageName())
            .setSpannedScope(childTarget)
            .build();
        target.add(exportedPackage);
        target.addSubScope(childTarget);
      }
      exportDatatypes(child, childTarget);
    }
  }
}
