package de.monticore.lang.sysmlactions._symboltable;

import de.monticore.symboltable.serialization.JsonPrinter;
import de.monticore.symboltable.serialization.json.JsonObject;
import de.monticore.types.check.SymTypeExpressionDeSer;

/**
 * Ergänzt den generierten Serializer um die handgeschriebenen Felder
 * returnType und argTypes von CalcDefSymbol. Ohne sie fehlen beide nach dem
 * Laden aus einer .sym-Datei, und CalcDef2FunctionSymbolAdapter bekommt null.
 */
public class CalcDefSymbolDeSer extends CalcDefSymbolDeSerTOP {

  protected static final String RETURN_TYPE = "returnType";

  protected static final String ARG_TYPES = "argTypes";

  @Override
  protected void serializeAddons(CalcDefSymbol toSerialize,
                                 SysMLActionsSymbols2Json s2j) {
    JsonPrinter p = s2j.getJsonPrinter();

    if (toSerialize.getReturnType() != null) {
      SymTypeExpressionDeSer.serializeMember(p, RETURN_TYPE,
          toSerialize.getReturnType());
    }
    if (toSerialize.getArgTypes() != null) {
      SymTypeExpressionDeSer.serializeMember(p, ARG_TYPES,
          toSerialize.getArgTypes());
    }
  }

  @Override
  public CalcDefSymbol deserialize(ISysMLActionsScope scope,
                                   JsonObject symbolJson) {
    CalcDefSymbol symbol = super.deserialize(scope, symbolJson);

    if (symbolJson.hasMember(RETURN_TYPE)) {
      symbol.setReturnType(
          SymTypeExpressionDeSer.deserializeMember(RETURN_TYPE, symbolJson,
              scope));
    }
    if (symbolJson.hasMember(ARG_TYPES)) {
      symbol.setArgTypes(
          SymTypeExpressionDeSer.deserializeListMember(ARG_TYPES, symbolJson,
              scope));
    }
    return symbol;
  }
}
