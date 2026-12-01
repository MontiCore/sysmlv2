/* (c) https://github.com/MontiCore/monticore */
package de.monticore.lang.kerml;

import de.monticore.lang.kerml._ast.ASTKerMLModel;
import de.monticore.lang.kerml._symboltable.IKerMLArtifactScope;
import de.monticore.lang.kermlelements._ast.ASTKerMLSuperclassing;
import de.monticore.lang.kermlelements._ast.ASTKerMLTyping;
import de.monticore.lang.kermlelements._ast.ASTSpecialization;
import de.monticore.lang.kermlelements._symboltable.DatatypeSymbol;
import de.monticore.lang.kermlelements._symboltable.FeatureSymbol;
import de.monticore.lang.kermlelements._symboltable.IKerMLElementsScope;
import de.monticore.lang.kermlelements._symboltable.KerMLPackageSymbol;
import de.monticore.symbols.basicsymbols.BasicSymbolsMill;
import de.monticore.types.check.SymTypeExpression;
import de.monticore.types.mcbasictypes._ast.ASTMCType;
import de.se_rwth.commons.logging.Log;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
    node.accept(traverser);
  }

  /**
   * Erstellt aus dem ArtifactScope eine separate Symboltabelle für den Export
   * und schreibt sie als kermlsym Datei.
   */
  @Override
  public void storeSymbols(IKerMLArtifactScope scope, String path) {
    var exportScope = KerMLMill.artifactScope();
    if (scope.isPresentName()) {
      exportScope.setName(scope.getName());
    }
    exportScope.setPackageName(scope.getPackageName());
    exportDatatypes(scope, exportScope);
    super.storeSymbols(exportScope, path);
  }

  private void exportDatatypes(IKerMLElementsScope source, IKerMLElementsScope target) {
    for (var datatype : source.getLocalDatatypeSymbols()) {
      var parameters = BasicSymbolsMill.scope();
      typeVariableNames(datatype).forEachOrdered(name ->
          parameters.add(BasicSymbolsMill.typeVarSymbolBuilder().setName(name)
              .setSpannedScope(BasicSymbolsMill.scope()).build()));
      target.add(BasicSymbolsMill.typeSymbolBuilder().setName(datatype.getName())
          .setFullName(datatype.getFullName())
          .setPackageName(datatype.getPackageName())
          .setSpannedScope(parameters).build());
    }

    for (var subScope : source.getSubScopes()) {
      var targetScope = target;
      if (subScope.isPresentSpanningSymbol()
          && subScope.getSpanningSymbol() instanceof KerMLPackageSymbol) {
        var sourcePackage = (KerMLPackageSymbol) subScope.getSpanningSymbol();
        targetScope = KerMLMill.scope();
        target.add(KerMLMill.kerMLPackageSymbolBuilder().setName(sourcePackage.getName())
            .setFullName(sourcePackage.getFullName())
            .setPackageName(sourcePackage.getPackageName())
            .setSpannedScope(targetScope).build());
        target.addSubScope(targetScope);
      }
      exportDatatypes(subScope, targetScope);
    }
  }

  private Stream<String> typeVariableNames(DatatypeSymbol datatype) {
    var features = new LinkedHashMap<String, FeatureSymbol>();
    collectEffectiveFeatures(datatype, features, new HashSet<>());
    return features.values().stream()
        .filter(feature -> {
          var types = featureTypes(feature).collect(Collectors.toList());
          return types.contains("Anything") || (types.isEmpty() && feature.isPresentAstNode());
        })
        .map(FeatureSymbol::getName);
  }

  private void collectEffectiveFeatures(DatatypeSymbol datatype,
      Map<String, FeatureSymbol> features, Set<DatatypeSymbol> visited) {
    if (!visited.add(datatype)) {
      return;
    }
    if (datatype.isPresentAstNode()) {
      datatype.getAstNode().streamSpecializations()
          .filter(ASTKerMLSuperclassing.class::isInstance)
          .flatMap(ASTSpecialization::streamSuperTypes)
          .map(ASTMCType::printType)
          .flatMap(name -> findDatatype(datatype.getEnclosingScope(), name).stream())
          .forEachOrdered(parent -> collectEffectiveFeatures(parent, features, visited));
    }
    // Ein späteres Feature mit Typangabe ersetzt ein früheres mit demselben Namen.
    for (var feature : datatype.getSpannedScope().getLocalFeatureSymbols()) {
      features.merge(feature.getName(), feature,
          (earlier, declared) -> featureTypes(declared).findAny().isEmpty() ? earlier : declared);
    }
  }

  private Optional<DatatypeSymbol> findDatatype(IKerMLElementsScope scope, String name) {
    String qualifiedName = name.replace("::", ".");
    return Stream.iterate(scope, Objects::nonNull, IKerMLElementsScope::getEnclosingScope)
        .flatMap(current -> current.resolveDatatypeDown(qualifiedName).stream())
        .findFirst();
  }

  private Stream<String> featureTypes(FeatureSymbol feature) {
    if (feature.isEmptyTypes() && feature.isPresentAstNode()) {
      return feature.getAstNode().streamSpecializations()
          .filter(ASTKerMLTyping.class::isInstance)
          .flatMap(ASTSpecialization::streamSuperTypes)
          .map(ASTMCType::printType);
    }
    return feature.streamTypes().map(SymTypeExpression::printFullName);
  }
}
