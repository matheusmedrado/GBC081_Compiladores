package codegen;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Valor, na TAM, do lexema de um literal. */
final class Literals {

    /** double em ponto fixo: o valor vezes SCALE, numa palavra. */
    static final int SCALE = 100;

    /** O maior valor de uma palavra da TAM do livro (TAM.Machine.maxintRep). */
    static final int MAXINT = 32767;

    private Literals() {
    }

    static int integer(String lexeme, int line) {
        return word(new BigDecimal(lexeme), lexeme, line);
    }

    /** 2.5 → 250; casas além da segunda são arredondadas (metade para cima). */
    static int fixed(String lexeme, int line) {
        return word(new BigDecimal(lexeme).movePointRight(2).setScale(0, RoundingMode.HALF_UP), lexeme, line);
    }

    /** O valor, se cabe numa palavra de 16 bits (-32767..32767, como na TAM do livro). */
    private static int word(BigDecimal value, String lexeme, int line) {
        if (value.abs().compareTo(BigDecimal.valueOf(MAXINT)) > 0) {
            throw new CodeGenError("linha " + line + ": literal " + lexeme
                    + " não cabe numa palavra da TAM (-32767..32767; double até 327.67)");
        }
        return value.intValueExact();
    }

    /** 'a' → 97, '\n' → 10. */
    static int character(String lexeme) {
        return unescape(lexeme.substring(1, lexeme.length() - 1)).charAt(0);
    }

    /** "a\tb" → a, tab, b. */
    static String string(String lexeme) {
        return unescape(lexeme.substring(1, lexeme.length() - 1));
    }

    /** As sequências de escape aceitas pelo scanner: \n \t \\ \" \'. */
    private static String unescape(String body) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c == '\\' && i + 1 < body.length()) {
                char e = body.charAt(++i);
                sb.append(e == 'n' ? '\n' : e == 't' ? '\t' : e);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
