package typecheck;

import de.monticore.lang.sysmlconstraints._ast.ASTConstraintUsage;
import de.monticore.lang.sysmlparts._ast.ASTAttributeDef;
import de.monticore.lang.sysmlv2.SysMLv2Mill;
import de.monticore.lang.sysmlv2.SysMLv2Tool;
import de.monticore.lang.sysmlv2._ast.ASTSysMLModel;
import de.monticore.symbols.basicsymbols._symboltable.TypeVarSymbol;
import de.monticore.symbols.oosymbols._symboltable.OOTypeSymbol;
import de.monticore.types.check.SymTypeExpression;
import de.monticore.types3.TypeCheck3;
import de.se_rwth.commons.logging.Log;
import de.se_rwth.commons.logging.LogStub;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class GenericAttributeFieldTest {

  private SysMLv2Tool tool;

  @BeforeEach
  void setUp() {
    LogStub.init();
    tool = new SysMLv2Tool();
    tool.init();
  }

  @Test
  void unspecifiedFieldsHaveSeparateTypeVariables() throws IOException {
    var ast = complete("attribute def Pair {"
        + " attribute leftField; attribute rightField; attribute count: int;"
        + " constraint { leftField } constraint { rightField } }"
        + "attribute pair: Pair;"
        + "constraint { pair.leftField } constraint { pair.rightField }");

    var definition = (ASTAttributeDef) ast.getSysMLElement(0);
    var pair = (OOTypeSymbol) definition.getEnclosingScope().resolveType("Pair").orElseThrow();
    var parameters = pair.getTypeParameterList();
    assertThat(parameters).hasSize(2);
    assertThat(parameters.get(0)).isNotSameAs(parameters.get(1));
    assertThat(((OOTypeSymbol) definition.getEnclosingScope().resolveType("Pair").orElseThrow())
        .getTypeParameterList()).containsExactlyElementsOf(parameters);

    var firstInside = TypeCheck3.typeOf(((ASTConstraintUsage) definition.getSysMLElement(3)).getExpression());
    var secondInside = TypeCheck3.typeOf(((ASTConstraintUsage) definition.getSysMLElement(4)).getExpression());
    assertTypeVariable(firstInside, parameters.get(0));
    assertTypeVariable(secondInside, parameters.get(1));
    assertTypeVariable(typeOf(ast, 2), parameters.get(0));
    assertTypeVariable(typeOf(ast, 3), parameters.get(1));
    assertThat(pair.getFieldList().stream().filter(f -> f.getName().equals("count"))
        .findFirst().orElseThrow().getType().printFullName()).isEqualTo("int");
    assertThat(Log.getFindings()).isEmpty();
  }

  @Test
  void genericFieldsAndUsagesAreInstantiatedIndependently() throws IOException {
    // The angle-bracket syntax is a MontiCore extension.
    var ast = complete("attribute def Pair { attribute leftField; attribute rightField; }"
        + "attribute numbersFirst: Pair<int, boolean>;"
        + "attribute flagsFirst: Pair<boolean, int>;"
        + "attribute unbound: Pair;"
        + "constraint { numbersFirst.leftField } constraint { numbersFirst.rightField }"
        + "constraint { flagsFirst.leftField } constraint { flagsFirst.rightField }"
        + "constraint { unbound.leftField } constraint { unbound.rightField }"
        + "constraint { numbersFirst.leftField } constraint { flagsFirst.leftField }");

    assertThat(typeOf(ast, 4).printFullName()).isEqualTo("int");
    assertThat(typeOf(ast, 5).printFullName()).isEqualTo("boolean");
    assertThat(typeOf(ast, 6).printFullName()).isEqualTo("boolean");
    assertThat(typeOf(ast, 7).printFullName()).isEqualTo("int");
    var first = typeOf(ast, 8);
    var second = typeOf(ast, 9);
    assertThat(first.isTypeVariable()).isTrue();
    assertThat(second.isTypeVariable()).isTrue();
    assertThat(first.asTypeVariable().getTypeVarSymbol())
        .isNotSameAs(second.asTypeVariable().getTypeVarSymbol());
    assertThat(typeOf(ast, 10).printFullName()).isEqualTo("int");
    assertThat(typeOf(ast, 11).printFullName()).isEqualTo("boolean");
    assertThat(Log.getFindings()).isEmpty();
  }

  @Test
  void explicitBaseAnythingWorksWithoutItsLibrarySymbol() throws IOException {
    assertThat(SysMLv2Mill.globalScope().resolveType("Base.Anything")).isEmpty();
    var ast = complete("attribute def Box { attribute content: Base::Anything; }"
        + "attribute box: Box; constraint { box.content }");
    var box = (OOTypeSymbol) ((ASTAttributeDef) ast.getSysMLElement(0))
        .getEnclosingScope().resolveType("Box").orElseThrow();

    assertThat(box.getTypeParameterList()).hasSize(1);
    assertTypeVariable(typeOf(ast, 2), box.getTypeParameterList().get(0));
    assertThat(Log.getFindings()).isEmpty();
  }

  @Test
  void unqualifiedAnythingWorksWithoutItsLibrarySymbol() throws IOException {
    var ast = complete("private import Base::Anything;"
        + "attribute def Box { attribute content: Anything; }"
        + "attribute box: Box; constraint { box.content }");
    var box = (OOTypeSymbol) ((ASTAttributeDef) ast.getSysMLElement(1))
        .getEnclosingScope().resolveType("Box").orElseThrow();

    assertThat(box.getTypeParameterList()).hasSize(1);
    assertTypeVariable(typeOf(ast, 3), box.getTypeParameterList().get(0));
    assertThat(Log.getFindings()).isEmpty();
  }

  @Test
  void resolvedBaseAnythingIsAlsoGeneric() throws IOException {
    var ast = complete("package Base { attribute def Anything; }"
        + "attribute def Box { attribute content: Base::Anything; }"
        + "attribute box: Box<int>; constraint { box.content }");
    var box = (OOTypeSymbol) ((ASTAttributeDef) ast.getSysMLElement(1))
        .getEnclosingScope().resolveType("Box").orElseThrow();

    assertThat(box.getTypeParameterList()).hasSize(1);
    assertThat(typeOf(ast, 3).printFullName()).isEqualTo("int");
    assertThat(Log.getFindings()).isEmpty();
  }

  @Test
  void otherNamedAndUnresolvedTypesAreNotGenericFields() throws IOException {
    var ast = complete("attribute def Anything;"
        + "attribute def Box { attribute named: Anything; attribute missing: MissingType;"
        + " attribute unrelated: Other::Anything; }");
    var box = (OOTypeSymbol) ((ASTAttributeDef) ast.getSysMLElement(1))
        .getEnclosingScope().resolveType("Box").orElseThrow();

    assertThat(box.getTypeParameterList()).isEmpty();
    assertThat(box.getFieldList().stream().filter(f -> f.getName().equals("named"))
        .findFirst().orElseThrow().getType().printFullName()).isEqualTo("Anything");
    assertThat(Log.getFindings()).anyMatch(f -> f.getMsg().contains("MissingType"));
    assertThat(Log.getFindings()).anyMatch(f -> f.getMsg().contains("Other.Anything"));
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void genericFieldsSurviveSymbolSerialization(boolean adaptBeforeSaving, @TempDir Path tempDir) throws IOException {
    var ast = SysMLv2Mill.parser().parse_String(
        "package M { attribute def Box { attribute field; } }").orElseThrow();
    var scope = tool.createSymbolTable(ast);
    tool.completeSymbolTable(ast);
    tool.finalizeSymbolTable(ast);
    if (adaptBeforeSaving) {
      var box = (OOTypeSymbol) scope.resolveType("M.Box").orElseThrow();
      assertThat(box.getTypeParameterList()).hasSize(1);
    }

    Path file = tempDir.resolve("M.sym");
    tool.storeSymbols(scope, file.toString());
    tool.init();
    var loaded = tool.loadSymbols(file.toString());
    var loadedBox = (OOTypeSymbol) loaded.resolveType("M.Box").orElseThrow();
    assertThat(loadedBox.getTypeParameterList()).hasSize(1);
    assertTypeVariable(loadedBox.getFieldList().get(0).getType(), loadedBox.getTypeParameterList().get(0));

    var usage = complete("attribute box: M::Box<int>; constraint { box.field }");
    assertThat(typeOf(usage, 1).printFullName()).isEqualTo("int");
    assertThat(Log.getFindings()).isEmpty();
  }

  private ASTSysMLModel complete(String model) throws IOException {
    var parsed = SysMLv2Mill.parser().parse_String(model);
    assertThat(parsed).as("findings: %s", Log.getFindings()).isPresent();
    var ast = parsed.orElseThrow();
    tool.createSymbolTable(ast);
    tool.completeSymbolTable(ast);
    tool.finalizeSymbolTable(ast);
    return ast;
  }

  private SymTypeExpression typeOf(ASTSysMLModel ast, int index) {
    return TypeCheck3.typeOf(((ASTConstraintUsage) ast.getSysMLElement(index)).getExpression());
  }

  private void assertTypeVariable(SymTypeExpression type, TypeVarSymbol parameter) {
    assertThat(type.isTypeVariable()).as("type: %s, findings: %s", type, Log.getFindings()).isTrue();
    assertThat(type.asTypeVariable().getTypeVarSymbol()).isSameAs(parameter);
  }
}
