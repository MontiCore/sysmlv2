package typecheck;

import de.monticore.lang.sysmlconstraints._ast.ASTConstraintUsage;
import de.monticore.lang.sysmlv2.SysMLv2Mill;
import de.monticore.lang.sysmlv2.SysMLv2Tool;
import de.monticore.lang.sysmlv2._ast.ASTSysMLModel;
import de.monticore.types.check.SymTypeExpression;
import de.monticore.types3.TypeCheck3;
import de.se_rwth.commons.logging.Log;
import de.se_rwth.commons.logging.LogStub;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.io.IOException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@Disabled("SequenceFunctions-Symbole sind noch nicht verfuegbar")
class SequenceFunctionsTest {
  private SysMLv2Tool tool = new SysMLv2Tool();

  @BeforeEach
  void setUp() {
    LogStub.init();
    tool.init();
  }

  @Test
  void sequenceFunctionsAreUsableInReachabilityExpressions() throws Exception {
    // Die Aufrufe aus Reachability mit typisierten Stellvertretern fuer die Bibliothek.
    var model = "private import SequenceFunctions::intersection;"
        + "private import SequenceFunctions::excludes;"
        + "attribute def EventStream { calc def values { return : int[*]; } }"
        + "attribute input: EventStream;"
        + "attribute actions: int[*];"
        + "attribute behavior: int;"
        + "attribute forbidden: int[*];"
        + "calc def ReachableStates { in controller: int; in events: int[*]; return : int[*]; }"
        + "constraint { input.values()->intersection(actions) }"
        + "constraint { ReachableStates(behavior, input.values())->excludes(forbidden) }";
    var ast = SysMLv2Mill.parser().parse_String(model).orElseThrow();
    tool.createSymbolTable(ast);
    tool.completeSymbolTable(ast);
    tool.finalizeSymbolTable(ast);
    List<ASTConstraintUsage> constraints = ast.getSysMLElementList().stream()
        .filter(ASTConstraintUsage.class::isInstance)
        .map(ASTConstraintUsage.class::cast).collect(Collectors.toList());

    assertThat(TypeCheck3.typeOf(constraints.get(0).getExpression()).printFullName())
        .isEqualTo("Collections.OrderedCollection<int>");
    assertThat(TypeCheck3.typeOf(constraints.get(1).getExpression()).printFullName())
      .isEqualTo("ScalarValues.Boolean");
    assertThat(Log.getFindings()).isEmpty();
  }

  @Test
  void loadsSequenceFunctions() {
    assertThat(tool.getGlobalScope().resolveSysMLPackage("SequenceFunctions")).isPresent();
    assertThat(tool.getGlobalScope().resolveFunction("SequenceFunctions.excludes")).isPresent();
    assertThat(tool.getGlobalScope().resolveFunction("SequenceFunctions.intersection")).isPresent();
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "SequenceFunctions::excludes(items, values)",
      "items->SequenceFunctions::excludes(values)",
      "items->excludes(values)",
      "SequenceFunctions::excludes(items, flags)"
  })
  void excludesReturnsBoolean(String expression) throws IOException {
    assertThat(typeOf(expression).printFullName()).isEqualTo("ScalarValues.Boolean");
    assertThat(Log.getFindings()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "SequenceFunctions::intersection(items, values)",
      "items->SequenceFunctions::intersection(values)",
      "items->intersection(values)",
      "SequenceFunctions::intersection(items, flags)"
  })
  void intersectionReturnsOrderedCollection(String expression) throws IOException {
    assertThat(typeOf(expression).printFullName()).isEqualTo("Collections.OrderedCollection<int>");
    assertThat(Log.getFindings()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "SequenceFunctions::excludes(items)",
      "SequenceFunctions::excludes(items, values, flags)",
      "SequenceFunctions::intersection(items)",
      "SequenceFunctions::intersection(items, values, flags)"
  })
  void rejectsIncorrectArgumentCount(String expression) throws IOException {
    assertThat(typeOf(expression).isObscureType()).isTrue();
    assertThat(Log.getErrorCount()).isPositive();
  }

  private SymTypeExpression typeOf(String expression) throws IOException {
    var ast = SysMLv2Mill.parser().parse_String(
        "private import SequenceFunctions::excludes;"
            + "private import SequenceFunctions::intersection;"
            + "attribute items: int[*]; attribute values: int[*];"
            + "attribute flags: ScalarValues::Boolean[*];"
            + "constraint { " + expression + " }").orElseThrow();
    tool.createSymbolTable(ast);
    tool.completeSymbolTable(ast);
    tool.finalizeSymbolTable(ast);
    var constraint = (ASTConstraintUsage) ast.getSysMLElement(ast.sizeSysMLElements() - 1);
    return TypeCheck3.typeOf(constraint.getExpression());
  }
}
