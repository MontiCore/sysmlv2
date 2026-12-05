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
import java.util.stream.Collectors;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.ParseException;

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

  /**
   * Durchläuft den Syntaxbaum und ergänzt die Feature-Symbole der vorhandenen Symboltabelle
   * um die aus den Typangaben berechneten Typausdrücke.
   */
  @Override
  public void completeSymbolTable(ASTKerMLModel node) {
    var traverser = KerMLMill.traverser();
    traverser.add4KerMLElements(new KerMLTypesCompleter());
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
    super.storeSymbols(exportScope, path);
  }

  /**
   * Exportiert KerML-Datentypen als MontiCore-Typsymbole mit Typvariablen und übernimmt
   * die Paketstruktur beim Durchlaufen der untergeordneten Scopes.
   *
   * @param source Scope mit den zu exportierenden Datentypen
   * @param target Scope, dem die erzeugten Typ- und Paketsymbole hinzugefügt werden
   */
  private void exportDatatypes(IKerMLElementsScope source, IKerMLElementsScope target) {
    for (var datatype : source.getLocalDatatypeSymbols()) {
      var parameters = BasicSymbolsMill.scope();
      var names = new LinkedHashSet<String>();
      scanTypeVariables(datatype, names, new HashSet<>());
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

  /**
   * Ermittelt Typvariablen aus lokalen und geerbten Features. Offene Features ohne Typangabe
   * oder mit Typ {@code Anything} liefern ihren Namen. Eine typisierte Neudefinition eines
   * offenen Features übernimmt die Typvariablen der referenzierten Datentypen.
   *
   * @param datatype Datentyp, dessen Features ausgewertet werden
   * @param names Ergebnismenge, der die gefundenen Namen hinzugefügt werden
   * @param visited bereits besuchte Datentypen, um Zyklen in den Typreferenzen abzufangen
   */
  private void scanTypeVariables(DatatypeSymbol datatype, Set<String> names,
      Set<DatatypeSymbol> visited) {
    if (!visited.add(datatype)) {
      return;
    }
    var features = new LinkedHashMap<String, Optional<FeatureSymbol>>();
    collectEffectiveFeatures(datatype, features, new HashSet<>());
    for (var openFeature : features.values()) {
      if (openFeature.isEmpty()) {
        continue;
      }
      var feature = openFeature.get();
      var types = featureTypes(feature);
      if (types.isEmpty() || types.contains("Anything")) {
        names.add(feature.getName());
      } else {
        var scope = feature.getEnclosingScope();
        for (var typeName : types) {
          scope.resolveDatatype(typeName)
              .ifPresent(referenced -> scanTypeVariables(referenced, names, visited));
        }
      }
    }
  }

  /**
   * Sammelt zuerst geerbte und danach lokale Features. Ein typisiertes Feature ersetzt
   * einen gleichnamigen Eintrag. Bei einer Neudefinition wird dabei ein gleichnamiges
   * offenes Feature weiterhin als Quelle für Typvariablen behandelt.
   *
   * @param datatype Datentyp, dessen lokale und geerbte Features gesammelt werden
   * @param features wirksames offenes Symbol pro Feature-Name oder ein leerer Eintrag
   *                 für ein Feature ohne Typvariablen
   * @param visited bereits besuchte Datentypen, um Zyklen in der Vererbung abzufangen
   */
  private void collectEffectiveFeatures(DatatypeSymbol datatype,
      Map<String, Optional<FeatureSymbol>> features, Set<DatatypeSymbol> visited) {
    if (!visited.add(datatype)) {
      return;
    }
    if (datatype.isPresentAstNode()) {
      var parentTypes = datatype.getAstNode().streamSpecializations()
          .filter(ASTKerMLSuperclassing.class::isInstance)
          .flatMap(ASTSpecialization::streamSuperTypes)
          .collect(Collectors.toList());
      for (var parentType : parentTypes) {
        datatype.getEnclosingScope().resolveDatatype(parentType.printType())
            .ifPresent(parent -> collectEffectiveFeatures(parent, features, visited));
      }
    }
    for (var feature : datatype.getSpannedScope().getLocalFeatureSymbols()) {
      var name = feature.getName();
      var types = featureTypes(feature);
      if (types.isEmpty() && features.containsKey(name)) {
        continue;
      }
      boolean hasAst = feature.isPresentAstNode();
      boolean redefinesOpenFeature = hasAst && features.getOrDefault(name, Optional.empty()).isPresent()
          && feature.getAstNode().streamSpecializations()
              .anyMatch(ASTKerMLFeatureRedefinition.class::isInstance);
      boolean open = types.contains("Anything") || (types.isEmpty() && hasAst)
          || redefinesOpenFeature;
      features.put(name, open ? Optional.of(feature) : Optional.empty());
    }
  }

  /**
   * Liest die vollständigen Typnamen aus dem Feature-Symbol. Wenn dort keine Typen
   * gespeichert sind und der AST vorliegt, werden die Typangaben aus dem AST gelesen.
   *
   * @param feature Feature-Symbol, dessen Typangaben gelesen werden
   * @return Typnamen in ihrer Reihenfolge oder eine leere Liste ohne Typangaben
   */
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
