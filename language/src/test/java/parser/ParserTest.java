/* (c) https://github.com/MontiCore/monticore */
package parser;

import de.monticore.expressions.expressionsbasis._ast.ASTExpression;
import de.monticore.lang.sysmlv2.SysMLv2Mill;
import de.monticore.lang.sysmlv2._ast.ASTSysMLModel;
import de.monticore.lang.sysmlv2._parser.SysMLv2Parser;
import de.se_rwth.commons.logging.Log;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testet, ob von uns gebrauchte Modelle geparst werden können
 */
public class ParserTest {

  private static final String MODEL_PATH = "src/test/resources/parser";

  private SysMLv2Parser parser = SysMLv2Mill.parser();

  @BeforeAll
  public static void init() {
    Log.init();
    SysMLv2Mill.init();
  }

  @BeforeEach
  public void reset() {
    parser.setError(false);
  }

  @ParameterizedTest(name = "{index} - {0} does parse w/o errors")
  @ValueSource(strings = {
      "packages.sysml",
      "imports.sysml",
      "ports.sysml",
      "parts.sysml",
      "states.sysml",
      "parallel_states.sysml",
      "actions.sysml",
      "items.sysml",
      "assert.sysml",
      "constraints.sysml",
      "requirements.sysml",
      "streams.sysml",
      "streamsFilter.sysml",
      "refinement.sysml",
      "cardinalities.sysml",
      "connections.sysml",
      "collections.sysml",
      "StateDecomposition1.sysml",
      "FlowConectionInterfaceExample.sysml",
      "StateActions.sysml",
      "ConditionalSuccessionExample-1.sysml",
      "FinalAsName.sysml"
  })
  public void testParsingModels(String modelName) throws IOException {
    Optional<ASTSysMLModel> ast = SysMLv2Mill.parser().parse(MODEL_PATH  + "/" + modelName);
    assertFalse(parser.hasErrors(), "Parsing should not have failed");
    assertTrue(ast.isPresent(), "The AST should have been created");
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "connect a to b;",
      "connect [0..1] a to [1] b;",
      "connect ([1] a, b, [1] targetEnd ::> c);"
  })
  public void testConnectionEndpointMultiplicity(String model) throws IOException {
    assertTrue(parser.parse_String(model).isPresent());
    assertFalse(parser.hasErrors());
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "connect a[0..1] to b;",
      "connect a to b[1];"
  })
  public void testRejectsPostfixConnectionEndpointMultiplicity(String model) throws IOException {
    boolean failQuick = Log.isFailQuickEnabled();
    Log.enableFailQuick(false);
    try {
      parser.parse_String(model);
      assertTrue(parser.hasErrors());
    } finally {
      Log.clearFindings();
      Log.enableFailQuick(failQuick);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "a.b \\subseteq c",
      "a.b \\subset c",
      "a.b \\supseteq c",
      "a.b \\supset c",
      "a.b \\sqsubseteq c",
  })
  public void testSubsetEq(String model) throws IOException {
    Optional<ASTExpression> ast = SysMLv2Mill.parser().parse_StringExpression(model);
    assertFalse(parser.hasErrors(), "Parsing should not have failed");
    assertTrue(ast.isPresent(), "The AST should have been created");
  }
}
