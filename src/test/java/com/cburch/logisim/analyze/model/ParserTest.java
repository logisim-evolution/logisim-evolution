/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.analyze.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ParserTest {

  private static final Expression A0 = Expressions.variable("a[0]");
  private static final Expression A1 = Expressions.variable("a[1]");
  private static final Expression C = Expressions.variable("c");

  private AnalyzerModel model;

  @BeforeEach
  void createModel() {
    model = new AnalyzerModel();
    model.setVariables(List.of(new Var("a", 2), new Var("c", 1)), List.of(new Var("y", 1)));
  }

  @Test
  void operatorAfterSubscriptIsKept() throws ParserException {
    assertEquals(Expressions.or(A1, C), Parser.parse("a[1]+c", model));
    assertEquals(Expressions.xor(A1, C), Parser.parse("a[1]^c", model));
    assertEquals(Expressions.not(A1), Parser.parse("a[1]'", model));
  }

  @Test
  void subscriptMayEndExpressionOrGroup() throws ParserException {
    assertEquals(A1, Parser.parse("a[1]", model));
    assertEquals(A1, Parser.parse("a[ 1 ]", model));
    assertEquals(
        Expressions.and(Expressions.or(C, A1), A0), Parser.parse("(c + a[1]) a[0]", model));
    assertEquals(
        Expressions.eq(Expressions.variable("y"), A1),
        Parser.parseMaybeAssignment("y = a[1]", model));
  }

  @Test
  void printedSubscriptsParseBackInEveryNotation() throws ParserException {
    final var expr = Expressions.or(Expressions.and(A1, Expressions.not(A0)), C);
    for (final var notation : Expression.Notation.values()) {
      if (notation == Expression.Notation.LATEX) continue; // output only
      assertEquals(expr, Parser.parse(expr.toString(notation), model), notation.name());
    }
  }

  @Test
  void renamingVariableKeepsTextAfterSubscript() {
    assertEquals("a[1]+d", Parser.replaceVariable("a[1]+c", "c", "d"));
    assertEquals("b[1] + c", Parser.replaceVariable("a[1] + c", "a[1]", "b[1]"));
  }

  @Test
  void unclosedSubscriptIsReported() {
    assertThrows(ParserException.class, () -> Parser.parse("a[1", model));
    assertThrows(ParserException.class, () -> Parser.parse("a[1+c", model));
  }
}
