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
import de.monticore.symbols.basicsymbols._symboltable.TypeSymbol;
import de.monticore.symbols.basicsymbols._symboltable.TypeSymbolSurrogate;
import de.monticore.types.check.SymTypeExpression;
import de.monticore.types.check.SymTypeExpressionFactory;
import de.monticore.types.mcbasictypes._ast.ASTMCType;
import de.se_rwth.commons.logging.Log;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
    var exportedTypes = new LinkedHashMap<DatatypeSymbol, TypeSymbol>();
    exportDatatypes(scope, exportScope, exportedTypes);
    exportedTypes.forEach((datatype, type) -> addSuperTypes(datatype, type, exportedTypes));
    super.storeSymbols(exportScope, path);
  }

  /**
   * Exportiert KerML-Datentypen als MontiCore-Typsymbole mit Typvariablen und übernimmt
   * die Paketstruktur beim Durchlaufen der untergeordneten Scopes.
   *
   * @param source Scope mit den zu exportierenden Datentypen
   * @param target Scope, dem die erzeugten Typ- und Paketsymbole hinzugefügt werden
   * @param exportedTypes zugehörige Typsymbole für die anschließende Verknüpfung
   */
  private void exportDatatypes(IKerMLElementsScope source, IKerMLElementsScope target,
      Map<DatatypeSymbol, TypeSymbol> exportedTypes) {
    for (var datatype : source.getLocalDatatypeSymbols()) {
      var parameters = BasicSymbolsMill.scope();
      var names = new LinkedHashSet<String>();
      scanTypeVariables(datatype, names, new HashSet<>());
      for (var name : names) {
        parameters.add(BasicSymbolsMill.typeVarSymbolBuilder().setName(name)
            .setSpannedScope(BasicSymbolsMill.scope()).build());
      }
      var type = BasicSymbolsMill.typeSymbolBuilder().setName(datatype.getName())
          .setFullName(datatype.getFullName())
          .setPackageName(datatype.getPackageName())
          .setSpannedScope(parameters).build();
      target.add(type);
      exportedTypes.put(datatype, type);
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
      exportDatatypes(subScope, targetScope, exportedTypes);
    }
  }

  private void addSuperTypes(DatatypeSymbol datatype, TypeSymbol type,
      Map<DatatypeSymbol, TypeSymbol> exportedTypes) {
    var parents = superDatatypes(datatype).distinct().collect(Collectors.toList());
    if (parents.isEmpty()) {
      return;
    }
    var features = new LinkedHashMap<String, FeatureSymbol>();
    collectEffectiveFeatures(datatype, features, new HashSet<>(), new HashSet<>());
    for (var parent : parents) {
      var exportedParent = exportedTypes.get(parent);
      if (exportedParent == null) {
        var parentReference = new TypeSymbolSurrogate(parent.getFullName());
        parentReference.setEnclosingScope(type.getEnclosingScope());
        type.addSuperTypes(SymTypeExpressionFactory.createTypeObject(parentReference));
      } else {
        // Die Vererbungsbeziehung bleibt auch ohne ableitbare Typargumente erhalten.
        type.addSuperTypes(typeReference(exportedParent, type, features, exportedTypes,
            new HashSet<>()).orElseGet(
                () -> SymTypeExpressionFactory.createTypeObject(exportedParent)));
      }
    }
  }

  /**
   * Belegt die Parameter des referenzierten Typs mit lokalen Typvariablen oder mit den
   * Typen redefinierter Features, etwa Collection<KeyValuePair<key, val>> für Map.
   */
  private Optional<SymTypeExpression> typeReference(TypeSymbol reference, TypeSymbol subtype,
      Map<String, FeatureSymbol> features, Map<DatatypeSymbol, TypeSymbol> exportedTypes,
      Set<TypeSymbol> visiting) {
    if (!visiting.add(reference)) {
      return Optional.empty();
    }
    try {
      var arguments = new ArrayList<SymTypeExpression>();
      for (var parameter : reference.getTypeParameterList()) {
        var variable = subtype.getSpannedScope().resolveTypeVarLocally(parameter.getName());
        if (variable.isPresent()) {
          arguments.add(SymTypeExpressionFactory.createTypeVariable(variable.get()));
          continue;
        }
        var feature = features.get(parameter.getName());
        if (feature == null) {
          return Optional.empty();
        }
        var types = featureTypes(feature);
        var bounds = types.stream()
            .flatMap(name -> resolveDatatype(feature.getEnclosingScope(), name).stream())
            .map(exportedTypes::get)
            .filter(Objects::nonNull)
            .flatMap(bound -> typeReference(bound, subtype, features, exportedTypes, visiting).stream())
            .collect(Collectors.toList());
        if (bounds.isEmpty() || bounds.size() != types.size()) {
          return Optional.empty();
        }
        arguments.add(SymTypeExpressionFactory.createIntersectionOrDefault(bounds.get(0), bounds));
      }
      return Optional.of(arguments.isEmpty()
          ? SymTypeExpressionFactory.createTypeObject(reference)
          : SymTypeExpressionFactory.createGenerics(reference, arguments));
    } finally {
      visiting.remove(reference);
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
    var features = new LinkedHashMap<String, FeatureSymbol>();
    var openFeatures = new HashSet<String>();
    collectEffectiveFeatures(datatype, features, openFeatures, new HashSet<>());
    for (var feature : features.values()) {
      if (!openFeatures.contains(feature.getName())) {
        continue;
      }
      var types = featureTypes(feature);
      if (types.isEmpty() || types.contains("Anything")) {
        names.add(feature.getName());
      } else {
        var scope = feature.getEnclosingScope();
        for (var typeName : types) {
          resolveDatatype(scope, typeName)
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
   * @param features wirksames Symbol pro Feature-Name
   * @param openFeatures Namen der Features, aus denen Typvariablen abgeleitet werden
   * @param visited bereits besuchte Datentypen, um Zyklen in der Vererbung abzufangen
   */
  private void collectEffectiveFeatures(DatatypeSymbol datatype,
      Map<String, FeatureSymbol> features, Set<String> openFeatures, Set<DatatypeSymbol> visited) {
    if (!visited.add(datatype)) {
      return;
    }
    superDatatypes(datatype)
        .forEach(parent -> collectEffectiveFeatures(parent, features, openFeatures, visited));
    for (var feature : datatype.getSpannedScope().getLocalFeatureSymbols()) {
      var name = feature.getName();
      var types = featureTypes(feature);
      if (types.isEmpty() && features.containsKey(name)) {
        continue;
      }
      boolean hasAst = feature.isPresentAstNode();
      boolean redefinesOpenFeature = hasAst && openFeatures.contains(name)
          && feature.getAstNode().streamSpecializations()
              .anyMatch(ASTKerMLFeatureRedefinition.class::isInstance);
      boolean open = types.contains("Anything") || (types.isEmpty() && hasAst)
          || redefinesOpenFeature;
      features.put(name, feature);
      if (open) {
        openFeatures.add(name);
      } else {
        openFeatures.remove(name);
      }
    }
  }

  private Stream<DatatypeSymbol> superDatatypes(DatatypeSymbol datatype) {
    if (!datatype.isPresentAstNode()) {
      return Stream.empty();
    }
    return datatype.getAstNode().streamSpecializations()
        .filter(ASTKerMLSuperclassing.class::isInstance)
        .flatMap(ASTSpecialization::streamSuperTypes)
        .flatMap(parent -> resolveDatatype(datatype.getEnclosingScope(), parent.printType()).stream());
  }

  private Optional<DatatypeSymbol> resolveDatatype(IKerMLElementsScope scope, String name) {
    return scope.resolveDatatype(name.replace("::", "."));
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
