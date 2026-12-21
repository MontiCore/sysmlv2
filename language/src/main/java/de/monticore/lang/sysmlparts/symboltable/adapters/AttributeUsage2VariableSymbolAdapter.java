/* (c) https://github.com/MontiCore/monticore */
package de.monticore.lang.sysmlparts.symboltable.adapters;

import com.google.common.base.Preconditions;
import de.monticore.lang.sysmlparts._symboltable.AttributeDefSymbol;
import de.monticore.lang.sysmlparts._symboltable.AttributeUsageSymbol;
import de.monticore.symbols.oosymbols._symboltable.FieldSymbol;
import de.monticore.symbols.oosymbols._symboltable.IOOSymbolsScope;
import de.monticore.symboltable.modifiers.AccessModifier;
import de.monticore.types.check.SymTypeExpression;
import de.monticore.types.check.SymTypeExpressionFactory;
import de.se_rwth.commons.SourcePosition;

public class AttributeUsage2VariableSymbolAdapter extends FieldSymbol {
  protected AttributeUsageSymbol adaptee;

  public AttributeUsage2VariableSymbolAdapter(AttributeUsageSymbol adaptee) {
    super(adaptee.getName());
    this.adaptee = adaptee;
    // For the time being field is public for TypeCheck compatibility
    this.setIsPublic(true);
  }

  protected AttributeUsageSymbol getAdaptee() {
    return adaptee;
  }

  @Override
  public void setName(String name) {
    Preconditions.checkNotNull(name);
    Preconditions.checkArgument(!name.isBlank());
    this.getAdaptee().setName(name);
  }

  @Override
  public String getName() {
    return this.getAdaptee().getName();
  }

  @Override
  public String getFullName() {
    return this.getAdaptee().getFullName();
  }

  @Override
  public IOOSymbolsScope getEnclosingScope() {
    return this.getAdaptee().getEnclosingScope();
  }

  @Override
  public SourcePosition getSourcePosition() {
    return this.getAdaptee().getSourcePosition();
  }

  @Override
  public SymTypeExpression getType() {
    var scope = getAdaptee().getEnclosingScope();
    if (scope.isPresentSpanningSymbol() && scope.getSpanningSymbol() instanceof AttributeDefSymbol) {
      var typeVar = new AttributeDef2TypeSymbolAdapter((AttributeDefSymbol) scope.getSpanningSymbol())
          .getFieldTypeParameter(getAdaptee());
      if (typeVar.isPresent()) {
        return SymTypeExpressionFactory.createTypeVariable(typeVar.get());
      }
    }
    return getAdaptee().getTypes(0);
  }

  @Override
  public AttributeUsage2VariableSymbolAdapter deepClone() {
    AttributeUsage2VariableSymbolAdapter clone = new AttributeUsage2VariableSymbolAdapter(this.getAdaptee());
    clone.setAccessModifier(this.getAccessModifier());
    clone.setEnclosingScope(this.getEnclosingScope());
    clone.setFullName(this.getFullName());
    clone.setIsReadOnly(this.isIsReadOnly());
    if (this.isPresentAstNode()) {
      clone.setAstNode(this.getAstNode());
    }
    if (this.getType() != null) {
      clone.setType(this.getType().deepClone());
    }
    return clone;
  }
}
