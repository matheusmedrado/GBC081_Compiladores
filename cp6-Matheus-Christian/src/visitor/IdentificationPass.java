package visitor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import ast.Assign;
import ast.Bin;
import ast.Block;
import ast.Call;
import ast.CallStmt;
import ast.Decl;
import ast.Expr;
import ast.FuncDecl;
import ast.Id;
import ast.If;
import ast.Literal;
import ast.Node;
import ast.Param;
import ast.Program;
import ast.Return;
import ast.StmtNode;
import ast.TypeNode;
import ast.Unary;
import ast.Var;
import ast.VarDecl;
import ast.While;
import symbols.Category;
import symbols.StackedSymbolTable;
import symbols.StandardEnvironment;
import symbols.Symbol;
import symbols.SymbolTable;
import types.Type;

/**
 * Passada de identificação: abre e fecha escopos, declara os nomes e grava
 * em cada uso o símbolo da declaração. Não usa instanceof nem switch sobre o
 * tipo do nó.
 *
 * No CP6 ela também grava em cada declaração (Var, Param, FuncDecl) o seu
 * símbolo, onde o gerador de código anota o deslocamento, e declara o
 * ambiente padrão (StandardEnvironment) no escopo global.
 *
 * No CP5 ela também grava no símbolo o tipo declarado (e, na função, a
 * assinatura), porque é aqui que o TypeNode está à mão na hora do declare.
 * Ela não confere tipos: isso é do TypeChecker, que só lê esses campos.
 *
 * A única construção de tabela concreta é analyze. O resto desta classe só
 * enxerga SymbolTable.
 */
public class IdentificationPass implements Visitor<Void> {

    /** Um uso, na ordem do texto. symbol é null quando o nome não foi declarado. */
    public static final class Use {
        public final Node site;
        public final int line;
        public final String name;
        public final Symbol symbol;

        Use(Node site, int line, String name, Symbol symbol) {
            this.site = site;
            this.line = line;
            this.name = name;
            this.symbol = symbol;
        }
    }

    private final SymbolTable table;
    private final List<String> errors = new ArrayList<String>();
    private final List<Use> uses = new ArrayList<Use>();

    /** Tipo do VarDecl que está sendo visitado, para os seus Var. */
    private Type declaredType = Type.ERROR;

    public IdentificationPass(SymbolTable table) {
        this.table = table;
    }

    /** Cria a pilha de mapas, roda a passada e descarta a tabela. */
    public static IdentificationPass analyze(Program program) {
        SymbolTable table = new StackedSymbolTable();
        IdentificationPass pass = new IdentificationPass(table);
        if (program != null) {
            program.accept(pass);
        }
        return pass;
    }

    public List<String> errors() {
        return Collections.unmodifiableList(errors);
    }

    public List<Use> uses() {
        return Collections.unmodifiableList(uses);
    }

    /**
     * Relatório determinístico. erros na ordem em que foram achados (a ordem
     * do texto, porque a passada é uma só, da esquerda para a direita) e
     * usos na mesma ordem. Nome não declarado termina em "?".
     */
    public String report() {
        StringBuilder out = new StringBuilder();
        out.append("erros:\n");
        for (String error : errors) {
            out.append(error).append('\n');
        }
        out.append("usos:\n");
        for (Use use : uses) {
            out.append("linha ").append(use.line).append(": ");
            out.append(use.name).append(" -> ");
            if (use.symbol == null) {
                out.append('?');
            } else {
                out.append(use.symbol.name).append('@');
                if (use.symbol.isPredefined()) {
                    out.append("predefinido");
                } else {
                    out.append(use.symbol.declaration.line());
                }
                out.append(' ').append(use.symbol.category.label());
            }
            out.append('\n');
        }
        return out.toString();
    }

    private Symbol define(String name, Category category, Node declaration, Type type) {
        Symbol symbol = new Symbol(name, category, declaration, table.level());
        symbol.type = type;
        if (table.declare(symbol)) {
            return symbol;
        }
        Symbol first = table.lookupLocal(name);
        if (first != null && first.isPredefined()) {
            errors.add("linha " + declaration.line() + ": '" + name
                    + "' já declarado neste escopo (nome predefinido)");
            return symbol;
        }
        int firstLine = first != null && first.declaration != null ? first.declaration.line() : 0;
        errors.add("linha " + declaration.line() + ": '" + name
                + "' já declarado neste escopo (linha " + firstLine + ")");
        return symbol;
    }

    /** lookup do nome de uso. Grava decl no nó chamador e acumula o erro. */
    private Symbol bind(Node site, String name) {
        Symbol symbol = table.lookup(name);
        uses.add(new Use(site, site.line(), name, symbol));
        if (symbol == null) {
            errors.add("linha " + site.line() + ": '" + name + "' não declarado");
        }
        return symbol;
    }

    @Override
    public Void visitProgram(Program node) {
        table.openScope();
        try {
            // O ambiente padrão (E/S) entra no escopo global antes do programa.
            for (Symbol predefined : StandardEnvironment.symbols()) {
                table.declare(predefined);
            }
            for (Decl declaration : node.declarations) {
                declaration.accept(this);
            }
        } finally {
            table.closeScope();
        }
        return null;
    }

    @Override
    public Void visitVarDecl(VarDecl node) {
        declaredType = Type.named(node.type.name);
        for (Var variable : node.variables) {
            variable.accept(this);
        }
        return null;
    }

    @Override
    public Void visitVar(Var node) {
        // O nome entra no escopo no declarador, antes do inicializador.
        // int c = c resolve para este c; int a = 1, b = a enxerga a.
        node.symbol = define(node.name, Category.VARIABLE, node, declaredType);
        if (node.initializer != null) {
            node.initializer.accept(this);
        }
        return null;
    }

    @Override
    public Void visitFuncDecl(FuncDecl node) {
        Category category = node.returnType == null ? Category.PROCEDURE : Category.FUNCTION;
        // O nome fica no escopo de fora antes de abrir o da função,
        // então o corpo pode chamar a si mesmo.
        Type returnType = node.returnType == null ? Type.VOID : Type.named(node.returnType.name);
        Symbol function = define(node.name, category, node, returnType);
        node.symbol = function;
        // A assinatura entra antes do corpo: a chamada recursiva já a enxerga.
        List<Type> parameterTypes = new ArrayList<Type>();
        for (Param parameter : node.parameters) {
            parameterTypes.add(Type.named(parameter.type.name));
        }
        function.parameters = Collections.unmodifiableList(parameterTypes);
        table.openScope();
        try {
            for (Param parameter : node.parameters) {
                parameter.accept(this);
            }
            // O bloco do corpo não abre outro escopo: é o mesmo dos parâmetros.
            // void f(int a) { int a; } é redeclaração. Um bloco interno abre.
            for (StmtNode statement : node.body.statements) {
                statement.accept(this);
            }
        } finally {
            table.closeScope();
        }
        return null;
    }

    @Override
    public Void visitParam(Param node) {
        node.symbol = define(node.name, Category.PARAMETER, node, Type.named(node.type.name));
        return null;
    }

    @Override
    public Void visitTypeNode(TypeNode node) {
        return null;
    }

    @Override
    public Void visitBlock(Block node) {
        table.openScope();
        try {
            for (StmtNode statement : node.statements) {
                statement.accept(this);
            }
        } finally {
            table.closeScope();
        }
        return null;
    }

    @Override
    public Void visitAssign(Assign node) {
        node.decl = bind(node, node.name);
        node.value.accept(this);
        return null;
    }

    @Override
    public Void visitCallStmt(CallStmt node) {
        node.call.accept(this);
        return null;
    }

    @Override
    public Void visitIf(If node) {
        node.condition.accept(this);
        node.thenBranch.accept(this);
        if (node.elseBranch != null) {
            node.elseBranch.accept(this);
        }
        return null;
    }

    @Override
    public Void visitWhile(While node) {
        node.condition.accept(this);
        node.body.accept(this);
        return null;
    }

    @Override
    public Void visitReturn(Return node) {
        if (node.value != null) {
            node.value.accept(this);
        }
        return null;
    }

    @Override
    public Void visitBin(Bin node) {
        node.left.accept(this);
        node.right.accept(this);
        return null;
    }

    @Override
    public Void visitUnary(Unary node) {
        node.operand.accept(this);
        return null;
    }

    @Override
    public Void visitId(Id node) {
        node.decl = bind(node, node.name);
        return null;
    }

    @Override
    public Void visitCall(Call node) {
        node.decl = bind(node, node.name);
        for (Expr argument : node.arguments) {
            argument.accept(this);
        }
        return null;
    }

    @Override
    public Void visitLiteral(Literal node) {
        return null;
    }
}
