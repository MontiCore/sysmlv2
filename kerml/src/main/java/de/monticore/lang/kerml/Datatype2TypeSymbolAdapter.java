/* (c) https://github.com/MontiCore/monticore */
package de.monticore.lang.kerml;

import de.monticore.lang.kermlelements._symboltable.DatatypeSymbol;
import de.monticore.lang.kermlelements._symboltable.FeatureSymbol;
import de.monticore.symbols.basicsymbols.BasicSymbolsMill;
import de.monticore.symbols.basicsymbols._symboltable.TypeSymbol;
import de.monticore.symbols.basicsymbols._symboltable.TypeVarSymbol;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;

public class Datatype2TypeSymbolAdapter extends TypeSymbol {

  public Datatype2TypeSymbolAdapter(DatatypeSymbol adaptee) {
    super(adaptee.getName());
    setSpannedScope(BasicSymbolsMill.scope());
    convertFeature2TypeVar(adaptee.getEffectiveFeatures()).forEach(this::addTypeVarSymbol);
  }

  /**
   * KerML kennt keine generischen Typen wie in MontiCore. Ein Feature vom
   * Typ Anything steht für eine Typvariable. Bei einem generischen Feature-Typ
   * übernehmen wir dessen freie Parameter, z. B. key und val von KeyValuePair.
   */
  protected List<TypeVarSymbol> convertFeature2TypeVar(List<FeatureSymbol> features) {
    var names = new LinkedHashSet<String>();
    for (var feature : features) {
      if (feature.getTypesList().stream().anyMatch(t -> t.printFullName().equals("Anything"))) {
        names.add(feature.getName());
      }
      for (var type : feature.getTypesList()) {
        if (type.hasTypeInfo()) {
          type.getTypeInfo().getTypeParameterList().forEach(p -> names.add(p.getName()));
        }
      }
    }
    return names.stream()
        .map(name -> BasicSymbolsMill.typeVarSymbolBuilder()
            .setName(name)
            .setSpannedScope(BasicSymbolsMill.scope())
            .build())
        .collect(Collectors.toList());
  }
}
