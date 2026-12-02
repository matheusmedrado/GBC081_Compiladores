package symbols;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import types.Type;

/**
 * O ambiente padrão: os procedimentos e a função de entrada e saída que todo
 * programa enxerga sem declarar, como no ambiente padrão do Triangle
 * (putint, puteol, getint). A linguagem não tem comando de E/S; estes nomes
 * são declarados no escopo global antes do programa, com nível 0 e sem nó
 * de declaração, e o gerador de código traduz cada chamada em primitivas
 * da TAM (ou numa rotina da biblioteca, no caso de putbool, putdouble e
 * putstr).
 */
public final class StandardEnvironment {

    private StandardEnvironment() {
    }

    /** Uma lista nova a cada programa: o gerador grava dados nos símbolos. */
    public static List<Symbol> symbols() {
        List<Symbol> all = new ArrayList<Symbol>();
        all.add(procedure("putint", Type.INT));
        all.add(procedure("putdouble", Type.DOUBLE));
        all.add(procedure("putchar", Type.CHAR));
        all.add(procedure("putbool", Type.BOOL));
        all.add(procedure("putstr", Type.STRING));
        all.add(procedure("puteol"));
        all.add(function("getint", Type.INT));
        return all;
    }

    private static Symbol procedure(String name, Type... parameters) {
        Symbol symbol = new Symbol(name, Category.PROCEDURE, null, 0);
        symbol.type = Type.VOID;
        symbol.parameters = Collections.unmodifiableList(Arrays.asList(parameters));
        return symbol;
    }

    private static Symbol function(String name, Type result) {
        Symbol symbol = new Symbol(name, Category.FUNCTION, null, 0);
        symbol.type = result;
        symbol.parameters = Collections.<Type>emptyList();
        return symbol;
    }
}
