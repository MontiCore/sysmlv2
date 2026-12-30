/* (c) https://github.com/MontiCore/monticore */
package de.monticore.lang.kerml;

import de.monticore.lang.kermlelements._ast.ASTFeature;
import de.monticore.lang.kermlelements._ast.ASTKerMLSuperclassing;
import de.monticore.lang.kermlelements._ast.ASTKerMLTyping;
import de.monticore.lang.kermlelements._ast.ASTSpecialization;
import de.monticore.lang.kermlelements._symboltable.DatatypeSymbol;
import de.monticore.lang.kermlelements._symboltable.FeatureSymbol;
import de.monticore.lang.kermlelements._visitor.KerMLElementsVisitor2;
import de.monticore.types.check.SymTypeExpressionFactory;
import de.monticore.types.mcbasictypes._ast.ASTMCType;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class KerMLTypesCompleter implements KerMLElementsVisitor2 {

  protected final Set<DatatypeSymbol> visited = new HashSet<>();

  @Override
  public void visit(DatatypeSymbol symbol) {
    if (!symbol.isPresentAstNode() || !visited.add(symbol)) {
      return;
    }

    var features = new LinkedHashMap<String, FeatureSymbol>();
    symbol.getAstNode().streamSpecializations()
        .filter(ASTKerMLSuperclassing.class::isInstance)
        .flatMap(ASTSpecialization::streamSuperTypes)
        .map(type -> symbol.getEnclosingScope().resolveDatatype(type.printType()))
        .flatMap(Optional::stream)
        .forEach(parent -> {
          visit(parent);
          parent.getEffectiveFeatures().forEach(f -> features.put(f.getName(), f));
        });

    for (var feature : symbol.getSpannedScope().getLocalFeatureSymbols()) {
      var inherited = features.put(feature.getName(), feature);
      if (inherited != null && feature.isEmptyTypes()) {
        feature.addAllTypes(inherited.getTypesList());
      }
    }
    symbol.setEffectiveFeatures(features.values());
  }

  @Override
  public void visit(ASTFeature node) {
    if (!node.isPresentSymbol()) {
      return;
    }

    var names = node.streamSpecializations()
        .filter(ASTKerMLTyping.class::isInstance)
        .flatMap(ASTSpecialization::streamSuperTypes)
        .map(ASTMCType::printType)
        .collect(Collectors.toList());
    if (node.isEmptySpecializations()) {
      names.add("Anything");
    }

    node.getSymbol().clearTypes();
    for (var name : names) {
      var type = KerMLMill.typeSymbolSurrogateBuilder()
          .setName(name)
          .setEnclosingScope(node.getEnclosingScope())
          .build();
      node.getSymbol().addTypes(SymTypeExpressionFactory.createTypeObject(type));
    }
  }
}
