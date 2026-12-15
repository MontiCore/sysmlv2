/* (c) https://github.com/MontiCore/monticore */
package de.monticore.lang.kermlelements._symboltable;

import java.util.Collection;
import java.util.List;

public class DatatypeSymbol extends DatatypeSymbolTOP {

  protected List<FeatureSymbol> effectiveFeatures;

  public DatatypeSymbol(String name) {
    super(name);
  }

  /**
   * Lokale und geerbte Features nach Auflösung der Redefinitionen.
   * Geerbte Symbole behalten den Scope ihres deklarierenden Datentyps.
   */
  public List<FeatureSymbol> getEffectiveFeatures() {
    return effectiveFeatures == null ? getSpannedScope().getLocalFeatureSymbols() : effectiveFeatures;
  }

  public void setEffectiveFeatures(Collection<FeatureSymbol> features) {
    this.effectiveFeatures = List.copyOf(features);
  }
}
