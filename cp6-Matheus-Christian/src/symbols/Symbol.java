package symbols;

import java.util.List;

import ast.Node;
import types.Type;

/**
 * Uma declaração. A passada de identificação preenche nome, categoria, nó,
 * nível e o tipo declarado: para variável e parâmetro, type é o tipo dela;
 * para procedimento e função, type é o tipo de retorno (VOID no
 * procedimento) e parameters são os tipos dos parâmetros, na ordem. O
 * verificador de tipos só lê esses campos. displacement é preenchido pelo
 * gerador de código. Os nomes do ambiente padrão (StandardEnvironment) não
 * têm nó de declaração: declaration é null.
 */
public class Symbol {

    public final String name;
    public final Category category;
    public final Node declaration;
    public final int level;

    /** Tipo declarado (ou de retorno). Null até a identificação preencher. */
    public Type type;

    /** Tipos dos parâmetros de procedimento e função. Null nas outras categorias. */
    public List<Type> parameters;

    /** Deslocamento no registro de ativação (d de d[SB] ou d[LB]), gravado pelo gerador. */
    public int displacement;

    public Symbol(String name, Category category, Node declaration, int level) {
        this.name = name;
        this.category = category;
        this.declaration = declaration;
        this.level = level;
    }

    /** Nome do ambiente padrão, sem declaração no programa. */
    public boolean isPredefined() {
        return declaration == null;
    }

    /** Procedimento ou função: pode ser chamado. */
    public boolean isCallable() {
        return category == Category.PROCEDURE || category == Category.FUNCTION;
    }

    @Override
    public String toString() {
        String where = declaration == null ? "predefinido" : String.valueOf(declaration.line());
        return name + "@" + where + " " + category.label() + " nível " + level;
    }
}
