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

    // typeVars hinzufügen
    var typeVars = convertFeature2TypeVar(adaptee.getEffectiveFeatures());
    setSpannedScope(BasicSymbolsMill.scope());
    typeVars.forEach(typeVar -> getSpannedScope().add(typeVar));
  }

  /**
   * Sammelt features mit Type "Base::Anything" und konvertiert sie zu
   * TypeVariablen. Es handelt sich um eine Heuristik: KerML kennt keine
   * generischen Typen wie sie es in MontiCore gibt. Die beste Erkennung von
   * etwas "generischem" scheint bisher der Typ eines Features zu sein.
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
