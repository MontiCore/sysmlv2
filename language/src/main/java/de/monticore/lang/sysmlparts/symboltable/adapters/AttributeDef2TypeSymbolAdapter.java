/* (c) https://github.com/MontiCore/monticore */
package de.monticore.lang.sysmlparts.symboltable.adapters;

import com.google.common.base.Preconditions;
import com.google.common.collect.Lists;
import de.monticore.lang.sysmlbasis._ast.ASTSysMLTyping;
import de.monticore.lang.sysmlparts._ast.ASTAttributeUsage;
import de.monticore.lang.sysmlparts._symboltable.AttributeDefSymbol;
import de.monticore.lang.sysmlparts._symboltable.AttributeUsageSymbol;
import de.monticore.lang.sysmlv2.SysMLv2Mill;
import de.monticore.lang.sysmlv2._symboltable.ISysMLv2Scope;
import de.monticore.symbols.basicsymbols.BasicSymbolsMill;
import de.monticore.symbols.basicsymbols._symboltable.IBasicSymbolsScope;
import de.monticore.symbols.basicsymbols._symboltable.TypeVarSymbol;
import de.monticore.symbols.oosymbols._symboltable.FieldSymbol;
import de.monticore.symbols.oosymbols._symboltable.IOOSymbolsScope;
import de.monticore.symbols.oosymbols._symboltable.OOTypeSymbol;
import de.monticore.types.mcbasictypes._ast.ASTMCQualifiedType;
import de.monticore.types.mcbasictypes._ast.ASTMCType;
import de.se_rwth.commons.SourcePosition;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class AttributeDef2TypeSymbolAdapter extends OOTypeSymbol {
  protected AttributeDefSymbol adaptee;

  public AttributeDef2TypeSymbolAdapter(AttributeDefSymbol adaptee) {
    super(Preconditions.checkNotNull(adaptee.getName()));
    this.adaptee = adaptee;
  }

  protected AttributeDefSymbol getAdaptee() {
    return adaptee;
  }

  @Override
  public void setName(String name) {
    Preconditions.checkNotNull(name);
    Preconditions.checkArgument(!name.isBlank());
    getAdaptee().setName(name);
  }

  @Override
  public String getName() {
    return getAdaptee().getName();
  }

  @Override
  public String getFullName() {
    return getAdaptee().getFullName();
  }

  @Override
  public IOOSymbolsScope getSpannedScope() {
    return getAdaptee().getSpannedScope();
  }

  @Override
  public IOOSymbolsScope getEnclosingScope() {
    return getAdaptee().getEnclosingScope();
  }

  @Override
  public SourcePosition getSourcePosition() {
    return getAdaptee().getSourcePosition();
  }

  @Override
  public List<TypeVarSymbol> getTypeParameterList() {
    var scope = (ISysMLv2Scope) getSpannedScope();
    for (var field : scope.getLocalAttributeUsageSymbols()) {
      if (isGenericField(field)) {
        String name = "__field_type_" + field.getName();
        if (scope.getLocalTypeVarSymbols().stream()
          .noneMatch(t -> t.getName().equals(name))
        ) {
          scope.add(BasicSymbolsMill.typeVarSymbolBuilder().setName(name)
            .setSpannedScope(SysMLv2Mill.scope()).build());
        }
      }
    }
    return scope.getLocalTypeVarSymbols();
  }

  public Optional<TypeVarSymbol> getFieldTypeParameter(AttributeUsageSymbol field) {
    if (!isGenericField(field)) {
      return Optional.empty();
    }
    String name = "__field_type_" + field.getName();
    return getTypeParameterList().stream()
      .filter(t -> t.getName().equals(name)).findFirst();
  }

  private static boolean isGenericField(AttributeUsageSymbol field) {
    if (
      field.isPresentAstNode() &&
      field.getAstNode() instanceof ASTAttributeUsage &&
      (field.getAstNode()).getSpecializationList().stream()
        .anyMatch(s -> !(s instanceof ASTSysMLTyping))
    ) {
      return false;
    }
    if (!field.getTypesList().isEmpty()) {
      return field.getTypesList().size() == 1 &&
        field.getTypes(0).printFullName().equals("Base.Anything");
    }
    if (
      !field.isPresentAstNode() ||
      !(field.getAstNode() instanceof ASTAttributeUsage)
    ) {
      // The AST is absent after deserialization; the stored type parameter
      // identifies which untyped field was unconstrained in the model.
      var scope = field.getEnclosingScope();
      return scope.getLocalTypeVarSymbols().stream()
        .anyMatch(t ->
          t.getName().equals("__field_type_" + field.getName()));
    }
    var specializations = (field.getAstNode()).getSpecializationList();
    return specializations.isEmpty() || (specializations.size() == 1 &&
      specializations.get(0) instanceof ASTSysMLTyping &&
      (specializations.get(0)).getSuperTypesList().size() == 1 &&
      isBaseAnything((specializations.get(0)).getSuperTypes(0)));
  }

  /** Recognize type even when the Base library is unavailable. */
  public static boolean isBaseAnything(ASTMCType type) {
    if (!(type instanceof ASTMCQualifiedType)) {
      return false;
    }
    var names = ((ASTMCQualifiedType) type).getNameList();
    if (names.equals(List.of("Base", "Anything"))) {
      return true;
    }
    if (!names.equals(List.of("Anything"))) {
      return false;
    }
    if (type.getDefiningSymbol().isPresent()) {
      return type.getDefiningSymbol().get().getFullName().equals("Base.Anything");
    }
    if (type.getEnclosingScope() instanceof IBasicSymbolsScope) {
      var resolved = ((IBasicSymbolsScope) type.getEnclosingScope()).resolveType("Anything");
      if (resolved.isPresent()) {
        return resolved.get().getFullName().equals("Base.Anything");
      }
    }
    return true;
  }

  @Override
  public List<FieldSymbol> getFieldList() {
    // ersetzt das "spannedScope == null" - wir können nicht auf das private Feld zugreifen und machen deswegen diesen
    // Murks.
    try {
      getSpannedScope();
    }
    catch(NullPointerException ex) {
      return Lists.newArrayList();
    }

    var attributes = ((ISysMLv2Scope)getSpannedScope()).getLocalAttributeUsageSymbols();
    return attributes.stream().map(a -> new AttributeUsage2VariableSymbolAdapter(a)).collect(Collectors.toList());
  }

  // TODO needed?
  public AttributeDef2TypeSymbolAdapter deepClone() {
    AttributeDef2TypeSymbolAdapter clone = new AttributeDef2TypeSymbolAdapter(
        this.getAdaptee());
    clone.setAccessModifier(this.getAccessModifier());
    clone.setEnclosingScope(this.getEnclosingScope());
    clone.setFullName(this.getFullName());
    if (this.isPresentAstNode()) {
      clone.setAstNode(this.getAstNode());
    }
    return clone;
  }
}
