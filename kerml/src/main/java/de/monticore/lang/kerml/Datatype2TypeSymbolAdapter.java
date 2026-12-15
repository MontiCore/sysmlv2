package de.monticore.lang.kerml;

import de.monticore.lang.kermlelements._symboltable.DatatypeSymbol;
import de.monticore.symbols.basicsymbols.BasicSymbolsMill;
import de.monticore.symbols.basicsymbols._symboltable.TypeSymbol;
import de.monticore.symbols.basicsymbols._symboltable.TypeVarSymbol;

public class Datatype2TypeSymbolAdapter extends TypeSymbol {

  public Datatype2TypeSymbolAdapter(DatatypeSymbol adaptee) {
    super(adaptee.getName());
    setSpannedScope(BasicSymbolsMill.scope());
    // Eigene Symbole anlegen, damit der Scope am AST unverändert bleibt.
    for (var parameter : adaptee.getSpannedScope().getLocalTypeVarSymbols()) {
      addTypeVarSymbol(createTypeVar(parameter.getName()));
    }
  }

  static TypeVarSymbol createTypeVar(String name) {
    return BasicSymbolsMill.typeVarSymbolBuilder()
        .setName(name)
        .setSpannedScope(BasicSymbolsMill.scope())
        .build();
  }
}
