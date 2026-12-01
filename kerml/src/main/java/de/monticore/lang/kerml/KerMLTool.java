/* (c) https://github.com/MontiCore/monticore */
package de.monticore.lang.kerml;

import de.monticore.lang.kerml._ast.ASTKerMLModel;
import de.monticore.lang.kerml._symboltable.IKerMLArtifactScope;
import de.monticore.lang.kermlelements._ast.ASTKerMLFeatureRedefinition;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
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
      var names = new LinkedHashSet<String>();
      collectTypeVariableNames(datatype, names, new HashSet<>());
      for (var name : names) {
        parameters.add(BasicSymbolsMill.typeVarSymbolBuilder().setName(name)
            .setSpannedScope(BasicSymbolsMill.scope()).build());
      }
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

  private void collectTypeVariableNames(DatatypeSymbol datatype, Set<String> names,
      Set<DatatypeSymbol> visited) {
    if (!visited.add(datatype)) {
      return;
    }
    var features = new LinkedHashMap<String, FeatureSymbol>();
    collectEffectiveFeatures(datatype, features, new HashSet<>());
    for (var feature : features.values()) {
      var types = featureTypes(feature);
      if (types.contains("Anything") || (types.isEmpty() && feature.isPresentAstNode())) {
        names.add(feature.getName());
        continue;
      }
      if (types.isEmpty() || !hasOpenFeatureOrigin(feature, new HashSet<>())) {
        continue;
      }
      for (var typeName : types) {
        var type = resolveInEnclosingScopes(feature.getEnclosingScope(), typeName,
            IKerMLElementsScope::resolveDatatypeDown);
        type.ifPresent(referenced -> collectTypeVariableNames(referenced, names, visited));
      }
    }
  }

  private boolean hasOpenFeatureOrigin(FeatureSymbol feature, Set<FeatureSymbol> visited) {
    if (!visited.add(feature)) {
      return false;
    }
    var types = featureTypes(feature);
    if (types.contains("Anything")) {
      return true;
    }
    if (!feature.isPresentAstNode()) {
      return false;
    }
    var redefinitions = feature.getAstNode().streamSpecializations()
        .filter(ASTKerMLFeatureRedefinition.class::isInstance)
        .flatMap(ASTSpecialization::streamSuperTypes)
        .collect(Collectors.toList());
    if (redefinitions.isEmpty()) {
      return types.isEmpty();
    }
    for (var redefinition : redefinitions) {
      String name = redefinition.printType().replace("::", ".");
      // The feature merge handles qualified redefinitions that keep the feature name.
      if (!name.endsWith("." + feature.getName())) {
        continue;
      }
      var target = resolveInEnclosingScopes(feature.getEnclosingScope(), name,
          IKerMLElementsScope::resolveFeatureDown);
      if (target.isPresent() && hasOpenFeatureOrigin(target.get(), visited)) {
        return true;
      }
    }
    return false;
  }

  private void collectEffectiveFeatures(DatatypeSymbol datatype,
      Map<String, FeatureSymbol> features, Set<DatatypeSymbol> visited) {
    if (!visited.add(datatype)) {
      return;
    }
    if (datatype.isPresentAstNode()) {
      var parentTypes = datatype.getAstNode().streamSpecializations()
          .filter(ASTKerMLSuperclassing.class::isInstance)
          .flatMap(ASTSpecialization::streamSuperTypes)
          .collect(Collectors.toList());
      for (var parentType : parentTypes) {
        var parent = resolveInEnclosingScopes(datatype.getEnclosingScope(), parentType.printType(),
            IKerMLElementsScope::resolveDatatypeDown);
        parent.ifPresent(base -> collectEffectiveFeatures(base, features, visited));
      }
    }
    // Ein späteres Feature mit Typangabe ersetzt ein früheres mit demselben Namen.
    for (var feature : datatype.getSpannedScope().getLocalFeatureSymbols()) {
      features.merge(feature.getName(), feature,
          (earlier, declared) -> featureTypes(declared).isEmpty() ? earlier : declared);
    }
  }

  private <S> Optional<S> resolveInEnclosingScopes(IKerMLElementsScope scope, String name,
      BiFunction<IKerMLElementsScope, String, Optional<S>> resolve) {
    String qualifiedName = name.replace("::", ".");
    for (var current = scope; current != null; current = current.getEnclosingScope()) {
      var symbol = resolve.apply(current, qualifiedName);
      if (symbol.isPresent()) {
        return symbol;
      }
    }
    return Optional.empty();
  }

  private List<String> featureTypes(FeatureSymbol feature) {
    if (feature.isEmptyTypes() && feature.isPresentAstNode()) {
      return feature.getAstNode().streamSpecializations()
          .filter(ASTKerMLTyping.class::isInstance)
          .flatMap(ASTSpecialization::streamSuperTypes)
          .map(ASTMCType::printType)
          .collect(Collectors.toList());
    }
    return feature.streamTypes().map(SymTypeExpression::printFullName).collect(Collectors.toList());
  }
}
